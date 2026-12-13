package com.example.live

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

class AttendanceGuardRepository(context: Context) : SQLiteOpenHelper(context, "attendance-guard.db", null, 1) {
    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "attendance-guard-v1"
        (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE history (sequence INTEGER PRIMARY KEY, account TEXT NOT NULL, id TEXT NOT NULL, payload BLOB NOT NULL, acknowledged INTEGER NOT NULL DEFAULT 0, UNIQUE(account,id))")
        db.execSQL("CREATE INDEX history_account ON history(account,sequence)")
        db.execSQL("CREATE TABLE chain_head (account TEXT PRIMARY KEY, head BLOB NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Missing Attendance Guard migration from $oldVersion to $newVersion")
    }

    private fun scope(account: String) = digest("Attendance Guard v1|" + account.uppercase(java.util.Locale.ROOT))

    private fun read(db: SQLiteDatabase, account: String): List<GuardEntry> {
        val entries = db.query("history", arrayOf("id", "payload", "acknowledged"), "account = ?", arrayOf(account),
            null, null, "sequence").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val entry = GuardEntry.decode(openSeal(cursor.getBlob(1), key, "$account/$id").decodeToString())
                    require(entry.id == id)
                    add(entry.copy(acknowledged = cursor.getInt(2) != 0))
                }
            }
        }
        val expected = db.query("chain_head", arrayOf("head"), "account = ?", arrayOf(account), null, null, null)
            .use { if (it.moveToFirst()) openSeal(it.getBlob(0), key, "$account/head").decodeToString() else "" }
        check(guardChainValid(entries) && expected == entries.lastOrNull()?.hash.orEmpty())
        return entries
    }

    private fun insert(db: SQLiteDatabase, account: String, entry: GuardEntry) {
        db.insertOrThrow("history", null, ContentValues().apply {
            put("account", account)
            put("id", entry.id)
            put("payload", seal(entry.encode().encodeToByteArray(), key, "$account/${entry.id}"))
            put("acknowledged", if (entry.acknowledged) 1 else 0)
        })
        check(db.replace("chain_head", null, ContentValues().apply {
            put("account", account)
            put("head", seal(entry.hash.encodeToByteArray(), key, "$account/head"))
        }) != -1L)
    }

    suspend fun entries(roll: String) = withContext(Dispatchers.IO) {
        val db = readableDatabase
        db.beginTransactionNonExclusive()
        try {
            read(db, scope(roll)).also { db.setTransactionSuccessful() }
        } finally { db.endTransaction() }
    }

    suspend fun append(roll: String, snapshot: GuardSnapshot, previous: GuardEntry?, recheck: GuardSnapshot?) =
        withContext(Dispatchers.IO) {
            val account = scope(roll)
            val db = writableDatabase
            db.beginTransaction()
            try {
                val history = read(db, account)
                val last = history.lastOrNull()
                val latestForFilter = history.lastOrNull { AttendanceComparisonEngine.compatible(it.snapshot, snapshot) }
                val entry = if (guardDuplicate(latestForFilter, snapshot, previous, recheck)) null else {
                    check(previous == null || history.any { it.id == previous.id && it.hash == previous.hash })
                    GuardEntry.create(snapshot, previous?.id.orEmpty(), recheck, last?.hash.orEmpty()).also {
                        insert(db, account, it)
                    }
                }
                db.setTransactionSuccessful()
                entry
            } finally {
                db.endTransaction()
            }
        }

    suspend fun acknowledge(roll: String, id: String) = withContext(Dispatchers.IO) {
        writableDatabase.update("history", ContentValues().apply { put("acknowledged", 1) },
            "account = ? AND id = ?", arrayOf(scope(roll), id))
    }

    suspend fun erase(roll: String) = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val account = scope(roll)
        db.beginTransaction()
        try {
            db.delete("history", "account = ?", arrayOf(account))
            db.delete("chain_head", "account = ?", arrayOf(account))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    suspend fun backup(roll: String, password: CharArray): ByteArray = withContext(Dispatchers.IO) {
        try {
            val history = entries(roll)
            val data = JSONArray(listOf(scope(roll), JSONArray(history.map { it.encode() })))
            GuardBackup.encrypt(data.toString().encodeToByteArray(), password)
        } finally { password.fill('\u0000') }
    }

    suspend fun restore(roll: String, password: CharArray, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val account = scope(roll)
        val data = try { JSONArray(GuardBackup.decrypt(bytes, password).decodeToString()) }
            finally { password.fill('\u0000') }
        require(data.getString(0) == account)
        val incoming = data.getJSONArray(1).strings().map(GuardEntry::decode)
        require(guardChainValid(incoming))
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = read(db, account)
            val common = minOf(existing.size, incoming.size)
            require(existing.take(common).map { it.hash } == incoming.take(common).map { it.hash })
            incoming.drop(common).forEach { insert(db, account, it) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    companion object {
        @Volatile private var instance: AttendanceGuardRepository? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AttendanceGuardRepository(context.applicationContext).also { instance = it }
        }
    }
}

private fun seal(bytes: ByteArray, key: SecretKey, associated: String): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    cipher.updateAAD(associated.encodeToByteArray())
    return cipher.iv + cipher.doFinal(bytes)
}

private fun openSeal(bytes: ByteArray, key: SecretKey, associated: String): ByteArray {
    require(bytes.size >= 28)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
    cipher.updateAAD(associated.encodeToByteArray())
    return cipher.doFinal(bytes, 12, bytes.size - 12)
}

internal object GuardBackup {
    private val header = "BITS-ATTENDANCE-1".encodeToByteArray()
    private fun key(password: CharArray, salt: ByteArray): SecretKey {
        require(password.size >= 12)
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        return try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally { spec.clearPassword() }
    }

    fun encrypt(bytes: ByteArray, password: CharArray): ByteArray {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        return header + salt + seal(bytes, key(password, salt), header.decodeToString())
    }

    fun decrypt(bytes: ByteArray, password: CharArray): ByteArray {
        require(bytes.size >= header.size + 44 && bytes.copyOfRange(0, header.size).contentEquals(header))
        val salt = bytes.copyOfRange(header.size, header.size + 16)
        return openSeal(bytes.copyOfRange(header.size + 16, bytes.size), key(password, salt), header.decodeToString())
    }
}
