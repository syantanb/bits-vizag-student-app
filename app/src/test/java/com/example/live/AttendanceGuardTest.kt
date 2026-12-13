package com.example.live

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AttendanceGuardTest {
    private fun fixture(attended: Int, held: Int, end: String = "20/11/2026",
        semester: String = "Synthetic semester", exclude: Boolean = false, name: String = "Synthetic subject"): GuardSnapshot {
        val stamp = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
            clear(); set(2026, Calendar.NOVEMBER, 21, 12, 0)
        }.timeInMillis
        return GuardSnapshot(semester, GuardRange("01/11/2026", end, exclude), stamp,
            listOf(listOf("Code","Subject","Held","Attend","%"), listOf("S001",name,held.toString(),attended.toString(),"80.0")),
            "http://115.245.45.2/ecap/Attendance.aspx")
    }

    @Test fun extendingRangeDoesNotClaimRemoval() {
        val old = fixture(85,100)
        val current = fixture(85,105,"21/11/2026")
        val unconfirmed = AttendanceComparisonEngine.compare(old,current)
        assertTrue(unconfirmed.any { it.type==GuardChangeType.INSUFFICIENT_EVIDENCE })
        assertFalse(unconfirmed.any(GuardChange::alert))
        val confirmed = AttendanceComparisonEngine.compare(old,current,old)
        assertTrue(confirmed.any { it.type==GuardChangeType.NORMAL_PERCENTAGE_DECREASE })
        assertFalse(confirmed.any(GuardChange::alert))
    }

    @Test fun historicalDecreasesIncreasesAndCorrectionsRequireExactRange() {
        val old = fixture(85,100)
        val later = fixture(88,105,"21/11/2026")
        assertTrue(AttendanceComparisonEngine.compare(old,later,fixture(78,100)).any {
            it.type==GuardChangeType.HISTORICAL_ATTENDANCE_DECREASE && it.verification==GuardVerification.EXACT_RANGE
        })
        assertTrue(AttendanceComparisonEngine.compare(old,later,fixture(89,101)).any {
            it.type==GuardChangeType.HISTORICAL_ATTENDANCE_INCREASE
        })
        assertTrue(AttendanceComparisonEngine.compare(old,later,fixture(89,101)).any {
            it.type==GuardChangeType.CONDUCTED_COUNT_CORRECTION
        })
        assertFalse(AttendanceComparisonEngine.compare(old,later,fixture(78,100,"19/11/2026")).any {
            it.verification==GuardVerification.EXACT_RANGE
        })
    }

    @Test fun subjectCodesSurviveDisplayNameChanges() {
        val old = fixture(5,10)
        val renamed = fixture(5,10,name="Renamed")
        assertEquals(GuardChangeType.NO_CHANGE,AttendanceComparisonEngine.compare(old,renamed).single().type)
        val replaced = renamed.copy(rows=listOf(renamed.rows.first(),listOf("OTHER","Other","10","5","50")))
        val types=AttendanceComparisonEngine.compare(old,replaced).map(GuardChange::type)
        assertTrue(GuardChangeType.SUBJECT_REMOVED in types)
        assertTrue(GuardChangeType.SUBJECT_ADDED in types)
    }

    @Test fun semestersAndFiltersCannotBeCompared() {
        val old=fixture(5,10)
        assertEquals(GuardChangeType.SEMESTER_CHANGED,
            AttendanceComparisonEngine.compare(old,fixture(5,10,semester="Other semester")).single().type)
        assertEquals(GuardChangeType.INCOMPARABLE_DATE_RANGE,
            AttendanceComparisonEngine.compare(old,fixture(5,10,exclude=true)).single().type)
        assertNull(fixture(0,0).count.percent)
    }

    @Test fun appendedEntriesKeepOriginalHashesAndRejectEdits() {
        val a=GuardEntry.create(fixture(5,10),"",null,"")
        val b=GuardEntry.create(fixture(6,10),a.id,fixture(6,10),a.hash)
        assertTrue(guardChainValid(listOf(a,b)))
        assertEquals(a,GuardEntry.decode(a.encode()))
        assertFalse(guardChainValid(listOf(b)))
        assertFalse(guardChainValid(listOf(a,b.copy(snapshot=fixture(7,10)))))
        assertFalse(guardChainValid(listOf(a,b.copy(recheck=null))))
        assertTrue(guardDuplicate(a,a.snapshot,null,null))
        assertFalse(guardDuplicate(a,b.snapshot,a,b.recheck))
        assertFalse(guardDuplicate(a,a.snapshot.copy(retrieved=a.snapshot.retrieved+86_400_000),null,null))
    }

    @Test fun encryptedBackupsRejectWrongPasswordsAndModifiedBytes() {
        val password="synthetic-fixture-passphrase".toCharArray()
        val plain=fixture(6,10).canonical().encodeToByteArray()
        val encrypted=GuardBackup.encrypt(plain,password)
        assertArrayEquals(plain,GuardBackup.decrypt(encrypted,password))
        assertFalse(encrypted.contentEquals(GuardBackup.encrypt(plain,password)))
        assertTrue(runCatching { GuardBackup.decrypt(encrypted,"wrong-password-here".toCharArray()) }.isFailure)
        encrypted[encrypted.lastIndex]=(encrypted.last().toInt() xor 1).toByte()
        assertTrue(runCatching { GuardBackup.decrypt(encrypted,password) }.isFailure)
    }

    @Test fun csvQuotesPortalTextAndNeutralizesFormulas() {
        assertEquals("\"'=SUM(A1)\"",csvField("=SUM(A1)"))
        assertEquals("\"Text,\"\"date\"\"\"",csvField("Text,\"date\""))
        assertEquals("\"-10\"",csvField("-10"))
    }
}
