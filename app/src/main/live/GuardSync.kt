package com.example.live

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

internal const val GUARD_INTENT = "attendance_guard_entry"

internal class GuardSettings(context: Context) {
    private val prefs = context.getSharedPreferences("guard", Context.MODE_PRIVATE)
    fun enabled(roll: String) = prefs.getBoolean("consent."+digest(roll), false)
    fun enable(roll: String, value: Boolean) {
        prefs.edit().putBoolean("consent."+digest(roll), value).apply()
    }
    var hours: Int
        get() = prefs.getInt("hours", 6)
        set(value) { prefs.edit().putInt("hours", value).apply() }
    var dailyHour: Int
        get() = prefs.getInt("dailyHour", 18)
        set(value) { prefs.edit().putInt("dailyHour", value).apply() }
    var wifi: Boolean
        get() = prefs.getBoolean("wifi", false)
        set(value) { prefs.edit().putBoolean("wifi", value).apply() }
    var historical: Boolean
        get() = prefs.getBoolean("historical", true)
        set(value) { prefs.edit().putBoolean("historical", value).apply() }
    var alerts: Boolean
        get() = prefs.getBoolean("alerts", true)
        set(value) { prefs.edit().putBoolean("alerts", value).apply() }
    var thresholds: Boolean
        get() = prefs.getBoolean("thresholds", true)
        set(value) { prefs.edit().putBoolean("thresholds", value).apply() }
    var reminders: Boolean
        get() = prefs.getBoolean("reminders", true)
        set(value) { prefs.edit().putBoolean("reminders", value).apply() }
    var lastSync: Long
        get() = prefs.getLong("lastSync", 0L)
        set(value) { prefs.edit().putLong("lastSync", value).apply() }
    var lastReminder: Long
        get() = prefs.getLong("lastReminder", 0L)
        set(value) { prefs.edit().putLong("lastReminder", value).apply() }
    val offsetMinutes: Int
        get() = prefs.getInt("offsetMinutes", -1).takeIf { it>=0 } ?: kotlin.random.Random.nextInt(30).also {
            prefs.edit().putInt("offsetMinutes", it).apply()
        }
    var scheduled: Boolean
        get() = prefs.getBoolean("scheduled", false)
        set(value) { prefs.edit().putBoolean("scheduled", value).apply() }
}

private fun dailyTarget(hour: Int): Calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
    set(Calendar.HOUR_OF_DAY, hour)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}

internal fun scheduleGuard(context: Context, enabled: Boolean) {
    val settings = GuardSettings(context)
    settings.scheduled = enabled
    val work = WorkManager.getInstance(context)
    if (!enabled || settings.hours == 0 || !settings.reminders) {
        work.cancelUniqueWork("attendance-guard-interval")
        work.cancelUniqueWork("attendance-guard-evening")
        return
    }
    val constraints = Constraints.Builder().setRequiredNetworkType(if (settings.wifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true).build()
    val periodic = PeriodicWorkRequestBuilder<AttendanceSyncWorker>(settings.hours.toLong(), TimeUnit.HOURS)
        .setInitialDelay(settings.hours*60L+settings.offsetMinutes, TimeUnit.MINUTES).setConstraints(constraints).build()
    val now = System.currentTimeMillis()
    val evening = dailyTarget(settings.dailyHour).apply { if (timeInMillis <= now) add(Calendar.DATE, 1) }
    val daily = PeriodicWorkRequestBuilder<AttendanceSyncWorker>(24, TimeUnit.HOURS)
        .setInitialDelay(evening.timeInMillis - now + TimeUnit.MINUTES.toMillis(settings.offsetMinutes.toLong()), TimeUnit.MILLISECONDS).setConstraints(constraints).build()
    work.enqueueUniquePeriodicWork("attendance-guard-interval", ExistingPeriodicWorkPolicy.UPDATE, periodic)
    work.enqueueUniquePeriodicWork("attendance-guard-evening", ExistingPeriodicWorkPolicy.UPDATE, daily)
}

class AttendanceSyncWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        val settings = GuardSettings(applicationContext)
        if (!settings.scheduled || settings.hours == 0 || !settings.reminders) return Result.success()
        val now = System.currentTimeMillis()
        val intervalDue = now - settings.lastSync >= TimeUnit.HOURS.toMillis(settings.hours.toLong())
        val evening = dailyTarget(settings.dailyHour).timeInMillis
        if ((intervalDue || (now >= evening && settings.lastSync < evening)) &&
            now - settings.lastReminder > TimeUnit.HOURS.toMillis(3)) {
            if (guardNotification(applicationContext, "", "Attendance Guard refresh due",
                    "Open the app and sign in to check your latest attendance.")) settings.lastReminder = now
        }
        return Result.success()
    }
}

internal fun guardNotification(context: Context, entry: String, title: String, message: String): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return false
    if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
        NotificationChannel("attendance_guard", "Attendance Guard", NotificationManager.IMPORTANCE_DEFAULT))
    val id = if (entry.isBlank()) title.hashCode() else entry.hashCode()
    val intent = Intent(context, MainActivity::class.java).putExtra(GUARD_INTENT, entry)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val pending = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    manager.notify(id, NotificationCompat.Builder(context, "attendance_guard")
        .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
        .setContentText(message).setVisibility(NotificationCompat.VISIBILITY_SECRET)
        .setContentIntent(pending).setAutoCancel(true).build())
    return true
}
