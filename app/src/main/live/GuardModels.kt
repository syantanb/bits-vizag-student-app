package com.example.live

import java.security.MessageDigest
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

data class GuardRange(val from: String, val to: String, val exclude: Boolean)
data class GuardSnapshot(
    val semester: String,
    val range: GuardRange,
    val retrieved: Long,
    val rows: Table,
    val source: String
) {
    val subjects get() = com.example.live.subjects(rows).orEmpty()
    val count get() = subjects.overall()
    val day get() = today(retrieved)
    fun canonical() = JSONArray(listOf(1, semester, range.from, range.to, range.exclude, retrieved,
        JSONArray(rows), source)).toString()

    companion object {
        fun parse(data: String): GuardSnapshot {
            val a = JSONArray(data)
            require(a.getInt(0) == 1)
            val result = GuardSnapshot(a.getString(1), GuardRange(a.getString(2), a.getString(3), a.getBoolean(4)),
                a.getLong(5), a.getJSONArray(6).table(), a.getString(7))
            require(result.canonical() == data && com.example.live.subjects(result.rows) != null)
            require(validDate(result.range.from, result.range.to) && validDate(result.range.to, result.day))
            require(result.source.startsWith("http://115.245.45.2/ecap/", ignoreCase = true) &&
                !result.source.contains('?') && !result.source.contains('#'))
            return result
        }
    }
}

enum class GuardChangeType {
    NORMAL_NEW_CLASSES, NORMAL_PERCENTAGE_DECREASE, ATTENDED_COUNT_INCREASE, ATTENDED_COUNT_DECREASE,
    HISTORICAL_ATTENDANCE_DECREASE, HISTORICAL_ATTENDANCE_INCREASE, CONDUCTED_COUNT_CORRECTION,
    ABSENT_COUNT_CORRECTION, SUBJECT_REMOVED, SUBJECT_ADDED, DATE_WISE_RECORD_CHANGED,
    ATTENDANCE_PERCENTAGE_CORRECTION, SEMESTER_CHANGED, INCOMPARABLE_DATE_RANGE, INSUFFICIENT_EVIDENCE, NO_CHANGE
}

enum class GuardVerification { EXACT_RANGE, POTENTIAL, OBSERVED, UNAVAILABLE }
data class GuardChange(val type: GuardChangeType, val verification: GuardVerification,
    val subject: String = "", val before: String = "", val after: String = "") {
    val alert get() = verification in setOf(GuardVerification.EXACT_RANGE, GuardVerification.POTENTIAL) &&
        type != GuardChangeType.NO_CHANGE
    val difference get() = before.toDoubleOrNull()?.let { b -> after.toDoubleOrNull()?.minus(b) }
}

object AttendanceComparisonEngine {
    fun compatible(a: GuardSnapshot, b: GuardSnapshot) = a.semester == b.semester &&
        a.range.from == b.range.from && a.range.exclude == b.range.exclude

    fun compare(previous: GuardSnapshot, current: GuardSnapshot, recheck: GuardSnapshot? = null): List<GuardChange> {
        if (previous.semester != current.semester) return listOf(GuardChange(GuardChangeType.SEMESTER_CHANGED, GuardVerification.OBSERVED))
        if (!compatible(previous, current) || !validDate(previous.range.to, current.range.to)) {
            return listOf(GuardChange(GuardChangeType.INCOMPARABLE_DATE_RANGE, GuardVerification.UNAVAILABLE))
        }
        val exact = if (previous.range == current.range) current else
            recheck?.takeIf { compatible(previous, it) && it.range == previous.range && it.retrieved >= previous.retrieved }
        val outcome = mutableListOf<GuardChange>()
        if (exact != null) {
            compareValues(previous, exact, GuardVerification.EXACT_RANGE, outcome)
            if (outcome.isEmpty()) outcome += GuardChange(GuardChangeType.NO_CHANGE, GuardVerification.EXACT_RANGE)
        } else if (previous.range != current.range) {
            outcome += GuardChange(GuardChangeType.INSUFFICIENT_EVIDENCE, GuardVerification.UNAVAILABLE)
            compareValues(previous, current, GuardVerification.POTENTIAL, outcome)
        }
        if (previous.range != current.range && current.count.total > previous.count.total) {
            outcome += GuardChange(GuardChangeType.NORMAL_NEW_CLASSES, GuardVerification.OBSERVED,
                "Overall", previous.count.total.toString(), current.count.total.toString())
            val start = previous.count.percent
            val end = current.count.percent
            if (exact != null && exact.count == previous.count && start != null && end != null && end < start &&
                current.count.attended >= previous.count.attended) {
                outcome += GuardChange(GuardChangeType.NORMAL_PERCENTAGE_DECREASE, GuardVerification.OBSERVED,
                    "Overall", "%.2f".format(java.util.Locale.US, start), "%.2f".format(java.util.Locale.US, end))
            }
        }
        return outcome
    }

    private fun compareValues(a: GuardSnapshot, b: GuardSnapshot, verification: GuardVerification, out: MutableList<GuardChange>) {
        val exact = verification == GuardVerification.EXACT_RANGE
        fun countChanges(label: String, old: Count, new: Count) {
            fun add(type: GuardChangeType, before: Int, after: Int) {
                out += GuardChange(type, verification, label, before.toString(), after.toString())
            }
            if (old.attended != new.attended) {
                val type = when {
                    exact && new.attended < old.attended -> GuardChangeType.HISTORICAL_ATTENDANCE_DECREASE
                    exact -> GuardChangeType.HISTORICAL_ATTENDANCE_INCREASE
                    new.attended < old.attended -> GuardChangeType.ATTENDED_COUNT_DECREASE
                    else -> GuardChangeType.ATTENDED_COUNT_INCREASE
                }
                if (exact || new.attended < old.attended) add(type, old.attended, new.attended)
                else out += GuardChange(type, GuardVerification.OBSERVED, label, old.attended.toString(), new.attended.toString())
            }
            if (old.total != new.total && (exact || new.total < old.total))
                add(GuardChangeType.CONDUCTED_COUNT_CORRECTION, old.total, new.total)
            if (exact && old.total - old.attended != new.total - new.attended)
                add(GuardChangeType.ABSENT_COUNT_CORRECTION, old.total - old.attended, new.total - new.attended)
        }
        countChanges("Overall", a.count, b.count)
        val oldSubjects = a.subjects.associateBy(Subject::key)
        val newSubjects = b.subjects.associateBy(Subject::key)
        for (id in oldSubjects.keys + newSubjects.keys) {
            val old = oldSubjects[id]
            val new = newSubjects[id]
            when {
                new == null && old != null -> out += GuardChange(GuardChangeType.SUBJECT_REMOVED, verification, old.name, old.count.attended.toString())
                old == null && new != null -> out += GuardChange(GuardChangeType.SUBJECT_ADDED,
                    if (exact) verification else GuardVerification.OBSERVED, new.name, after = new.count.attended.toString())
                old != null && new != null -> {
                    countChanges(new.name, old.count, new.count)
                    if (exact && old.portalPercent != null && new.portalPercent != null && old.portalPercent != new.portalPercent)
                        out += GuardChange(GuardChangeType.ATTENDANCE_PERCENTAGE_CORRECTION, verification, new.name,
                            old.portalPercent.toString(), new.portalPercent.toString())
                }
            }
        }
    }
}

data class GuardEntry(val id: String, val snapshot: GuardSnapshot, val previousId: String,
    val recheck: GuardSnapshot?, val previousHash: String, val hash: String, val acknowledged: Boolean = false) {
    private fun content() = JSONArray(listOf(id, snapshot.canonical(), previousId, recheck?.canonical().orEmpty(), previousHash))
    fun encode() = content().put(hash).toString()
    fun valid() = digest(content().toString()) == hash
    val recheckId get() = recheck?.let { "historical-" + digest(it.canonical()) }

    companion object {
        fun create(snapshot: GuardSnapshot, previousId: String, recheck: GuardSnapshot?, previousHash: String): GuardEntry {
            val entry = GuardEntry(UUID.randomUUID().toString(), snapshot, previousId, recheck, previousHash, "")
            return entry.copy(hash = digest(entry.content().toString()))
        }

        fun decode(value: String): GuardEntry {
            val a = JSONArray(value)
            val entry = GuardEntry(a.getString(0), GuardSnapshot.parse(a.getString(1)), a.getString(2),
                a.getString(3).takeIf(String::isNotEmpty)?.let(GuardSnapshot::parse), a.getString(4), a.getString(5))
            require(entry.valid() && entry.encode() == value)
            return entry
        }
    }
}

fun guardChainValid(entries: List<GuardEntry>): Boolean {
    var hash = ""
    val ids = mutableSetOf<String>()
    for (entry in entries) {
        if (!entry.valid() || entry.previousHash != hash || entry.id in ids ||
            (entry.previousId.isNotEmpty() && entry.previousId !in ids)) return false
        hash = entry.hash
        ids += entry.id
    }
    return true
}

fun guardBaseline(entries: List<GuardEntry>, current: GuardSnapshot): GuardEntry? {
    val matching = entries.filter { AttendanceComparisonEngine.compatible(it.snapshot, current) }
    return matching.lastOrNull { it.snapshot.day != current.day } ?: matching.lastOrNull()
}

fun guardDuplicate(last: GuardEntry?, snapshot: GuardSnapshot, baseline: GuardEntry?, recheck: GuardSnapshot?): Boolean =
    last != null && last.snapshot.day == snapshot.day && last.snapshot.range == snapshot.range &&
        last.snapshot.semester == snapshot.semester && last.snapshot.rows == snapshot.rows &&
        last.snapshot.source == snapshot.source && (recheck == null ||
            (last.previousId == baseline?.id && last.recheck?.rows == recheck.rows))
