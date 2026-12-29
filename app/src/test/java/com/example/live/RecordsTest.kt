package com.example.live

import org.junit.Assert.*
import org.junit.Test

class RecordsTest {
    @Test fun cumulativeByDefaultAndManualFiltersStayEditable(){
        assertEquals(AttendanceMode.TillNow, Ui().filter.mode)
        for(mode in AttendanceMode.entries){
            val manual=AttendanceFilter(mode,true,"05/2026")
            val cumulative=manual.copy(mode=AttendanceMode.TillNow)
            assertEquals(cumulative,manual.entering(Module.ATTENDANCE,Module.HOME))
            assertEquals(cumulative,manual.entering(Module.MORE,Module.ATTENDANCE))
            assertEquals(manual,manual.entering(Module.ATTENDANCE,Module.ATTENDANCE))
            assertEquals(manual.copy(mode=AttendanceMode.Period),manual.forGuard())
            assertEquals("Till now • Other subjects excluded",cumulative.label("",""))
        }
    }
    private val header=listOf("Code","Subject","Total","Attended")
    private val sample=listOf(header,listOf("X","A","2","1"),listOf("Y","B","8","8"))
    @Test fun weightedAndZero(){
        assertEquals(90.0,subjects(sample)!!.overall().percent!!,0.001)
        assertNull(Count(0,0).percent)
    }
    @Test fun rejectPartialAndAmbiguous(){
        assertNull(subjects(sample+listOf(listOf("Z","C","1","2"))))
        assertNull(subjects(sample+listOf(sample.last())))
        assertNull(subjects(sample+listOf(listOf("","Total","10","8"))))
        assertNull(subjects(listOf(header)))
    }
    @Test fun exactBoundaries(){
        for(g in listOf(75,80,85,90)) for(total in 1..80) for(a in 0..total){
            val c=Count(a,total)
            val n=c.needed(g)
            val k=c.misses(g)
            assertTrue((a+n)*100 >= (total+n)*g)
            if(n>0) assertTrue((a+n-1)*100 < (total+n-1)*g)
            if(n==0L) assertTrue(a*100 >= (total+k)*g)
            assertTrue(a*100 < (total+k+1)*g)
        }
    }
    @Test fun kolkataMidnight(){
        assertEquals("01/01/1970",today(66599999L))
        assertEquals("02/01/1970",today(66600000L))
        assertFalse(validDate("31/02/2026","01/03/2026"))
        assertFalse(validDate("03/03/2026","01/03/2026"))
        assertTrue(validDate("01/03/2026","01/03/2026"))
    }
    @Test fun attendanceRequiresAnExactUnambiguousRoll() {
        assertTrue(reportMatches("Attendance Report RollNo : ABC1 Student Name : Test","abc1"))
        assertFalse(reportMatches("Roll No : ABC10", "ABC1"))
        assertFalse(reportMatches("Roll No : ABC1 Roll No : XYZ2", "ABC1"))
        assertFalse(reportMatches("Student Name : ABC1", "ABC1"))
    }
    @Test fun requireMatchingIdentity(){
        val text="Roll No :\tABC1\tStudent Name :\tTest\nSemester :\t2"
        assertNotNull(profile(text,"abc1"))
        assertNull(profile(text,"ABC"))
        assertNull(profile("Roll No : ABC1","ABC1"))
        assertNull(profile("Welcome ABC1","ABC1"))
    }
    @Test fun offlineDoesNotAuthenticate(){
        val state=Ui(records=mapOf(Module.PROFILE to Record(listOf(listOf("Name","Test")))),status=Status.CACHED_REAL_DATA)
        assertTrue(state.signedIn)
        assertFalse(state.live)
        assertTrue(state.fresh.isEmpty())
        assertTrue(state.copy(status=Status.LOADING).busy)
        assertFalse(state.copy(status=Status.NETWORK_ERROR).busy)
    }

    @Test fun rejectUnrelatedTables(){
        val marks=listOf(listOf("Subject","Grade"),listOf("A","B"))
        assertTrue(Module.MARKS.accepts(marks))
        assertFalse(Module.TIMETABLE.accepts(marks))
        assertFalse(Module.MARKS.accepts(marks.take(1)))
        assertFalse(Module.MARKS.accepts(marks+listOf(listOf("incomplete"))))
    }
    @Test fun mergedTotalAndCalendar(){
        val table=listOf(listOf("Sl.No.","Subject","Held","Attend","%"),
            listOf("1","A","5","4","80"),listOf("TOTAL","","5","4","80"))
        assertEquals(Count(4,5),subjects(table)!!.overall())
        val calendar=listOf(listOf("No","Start Date","End Date","Description"),
            listOf("1","01/01/2025","03/01/2025","Instruction Period Cycle-1"),
            listOf("2","04/01/2025","05/01/2025","End Examinations"))
        assertEquals("01/01/2025",semesterStart(calendar,"04/01/2025"))
        assertNull(semesterStart(calendar,"06/01/2025"))
    }
    @Test fun registerIsSeparateFromAcademics(){
        assertTrue("acadamicregister" in Module.REGISTER.keys)
        assertFalse("acadamicregister" in Module.ACADEMICS.keys)
        assertTrue("academiccalender" in Module.CALENDAR.keys)
        assertEquals(listOf(Module.HOME,Module.ATTENDANCE,Module.ACADEMICS,Module.TIMETABLE,Module.MORE),Module.entries.take(5))
    }

    @Test fun headingOnlyScheduleIsNotAClassList(){
        assertFalse(Module.TIMETABLE.accepts(listOf(listOf("Day of week","Period 1","Period 2"))))
        assertTrue(Module.TIMETABLE.accepts(listOf(listOf("Day of week","Period 1"),listOf("Monday","Seminar"))))
    }
}
