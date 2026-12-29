package com.example.live

import java.text.SimpleDateFormat
import java.util.*
import org.json.*

enum class Status {
    NOT_REQUESTED, CONNECTING, AUTHENTICATING, LOADING, VERIFIED_REAL_DATA, CACHED_REAL_DATA,
    VERIFIED_EMPTY, SESSION_EXPIRED, NETWORK_ERROR, PARSER_ERROR, MODULE_UNAVAILABLE
}

enum class Module(val title:String, vararg aliases:String) {
    HOME("Home"), ATTENDANCE("Attendance","Student Attendance","Attendance Report","View Attendance","My Attendance"),
    ACADEMICS("Academics"),
    TIMETABLE("Timetable","Class Timetable","Weekly Timetable"), MORE("More"),
    REGISTER("Academic register","Acadamic Register","Subjects","Course Information"),
    PROFILE("Profile","Student Profile","My Profile","Student Details"),
    HISTORY("Attendance history"), MARKS("Marks","Marks & Grades","Results","Internal Marks","Exam Results"),
    BACKLOGS("Backlogs"), EXAMS("Examinations","Exam Schedule","Examination Schedule"),
    ASSIGNMENTS("Assignments","Assignments Report"), PENDING("Pending assignments","Class Assignments"), LIBRARY("Library","Borrowed Books","Library Books"),
    NOTICES("Notices","Circulars","Notice Board"), FEES("Fees","Fee Details","Fee Information"),
    CALENDAR("Academic calendar","Academic calender"), LESSONS("Lesson plan"), TOPICS("Topics covered"), PROJECTS("Projects","Project Search"),
    RESOURCES("Resources","Study Material"), TRANSPORT("Transport","Bus Routes"), EVENTS("Events"),
    PASSES("Gate passes"), TICKETS("Hall tickets"), SETTINGS("Portal connector");
    val keys=(listOf(title)+aliases).map { it.lowercase().replace(Regex("[^a-z0-9]"),"") }
}

fun dateFormat() = SimpleDateFormat("dd/MM/yyyy",Locale.US).apply {
    timeZone=TimeZone.getTimeZone("Asia/Kolkata")
    isLenient=false
}
fun today(now:Long=System.currentTimeMillis())=dateFormat().format(Date(now))
fun validDate(s:String,end:String):Boolean = runCatching {
    val f=dateFormat()
    val d=f.parse(s)!!
    f.format(d)==s && !d.after(f.parse(end))
}.getOrDefault(false)

data class Count(val attended:Int,val total:Int) {
    init { require(attended in 0..total) }
    val percent get()=if(total==0) null else 100.0*attended/total
    fun needed(target:Int)=maxOf(0L,(target.toLong()*total-100L*attended+99-target)/(100-target))
    fun misses(target:Int)=maxOf(0L,100L*attended/target-total)
}
typealias Table=List<List<String>>
data class Subject(val name:String,val count:Count,val code:String="",val portalPercent:Double?=null) {
    val key get() = (if(code.isBlank()) "label:"+name else "code:"+code).trim().uppercase(Locale.ROOT)
}
fun List<Subject>.overall()=Count(sumOf{it.count.attended},sumOf{it.count.total})

fun subjects(table:Table):List<Subject>? {
    for ((i,row) in table.withIndex()) {
        val h=row.map{it.lowercase().replace(Regex("[^a-z]"),"")}
        val name=h.indexOfFirst{it in listOf("subject","subjectname","course","coursename","paper","subjectcode")}
        val code=h.indexOfFirst{it in listOf("code","subjectcode","coursecode")}
        val percent=row.indexOfFirst{it.trim()=="%" || it.lowercase() in listOf("percent","percentage","attendance %")}
        val total=h.indexOfFirst{it in listOf("total","held","conducted","classesheld","totalclasses","conductedclasses","classesconducted","totalconducted","noofclassesheld","totalclassesconducted")}
        val present=h.indexOfFirst{it in listOf("present","attend","attended","classesattended","attendedclasses","totalattended","noofclassesattended")}
        if(minOf(name,total,present)<0) continue
        val out=mutableListOf<Subject>()
        var summary:Count?=null
        for(r in table.drop(i+1)){
            if(r.all(String::isBlank)) continue
            if(r.size!=row.size) return null
            val n=r[name].ifBlank { r.first().takeIf{it.equals("total",true)} ?: return null }
            val a=r[present].toIntOrNull() ?: return null
            val t=r[total].toIntOrNull() ?: return null
            if(n.isBlank() || t !in 0..100000 || a !in 0..t) return null
            if(n.lowercase() in listOf("total","grand total","overall")) summary=Count(a,t)
            else out.add(Subject(n,Count(a,t),r.getOrNull(code).orEmpty(),r.getOrNull(percent)?.trimEnd('%')?.toDoubleOrNull()))
        }
        if(summary!=null && summary!=out.overall()) return null
        return out.takeIf { it.isNotEmpty() && it.map(Subject::key).distinct().size==it.size }
    }
    return null
}

fun semesterStart(table:Table,end:String):String? {
    if(table.firstOrNull()?.drop(1)!=listOf("Start Date","End Date","Description")) return null
    val rows=table.drop(1)
    if(rows.any{it.size!=4 || !validDate(it[1],it[2])}) return null
    val from=rows.singleOrNull{it[3].equals("Instruction Period Cycle-1",true)}?.get(1) ?: return null
    val until=rows.singleOrNull{it[3].equals("End Examinations",true)}?.get(2) ?: return null
    return from.takeIf{validDate(from,end) && validDate(end,until)}
}

internal fun reportMatches(report: String, roll: String): Boolean {
    val ids = Regex("""(?i)\b(?:roll\s*(?:no\.?|number)|reg(?:istration)?\s*no\.?)\s*[:\-]?\s*([a-z0-9_/.-]+)""")
        .findAll(report).map { it.groupValues[1] }.toList()
    return ids.isNotEmpty() && ids.all { it.equals(roll, true) }
}

fun profile(text:String,roll:String):Table? {
    val fields=Regex("""(?i)\b(roll\s*(?:no\.?|number)|reg(?:istration)?\s*no\.?|student name|name|branch|department|course|section|semester|year|academic (?:batch|year)|current semester|semester start date|sgpa|cgpa)\s*[:\-]\s*([^\t\n]{1,100})""")
        .findAll(text).map{listOf(it.groupValues[1],it.groupValues[2].trim())}.toList()
    return fields.takeIf { rows -> rows.any { (k,v)->(k.startsWith("roll",true)||k.startsWith("reg",true)) && v.equals(roll,true) } &&
        rows.any{(k,v)->k.endsWith("name",true) && v.isNotBlank()} }
}
fun JSONArray.strings()=List(length()){getString(it)}
fun JSONArray.table():Table=List(length()){getJSONArray(it).strings()}
fun JSONObject.pages():List<JSONObject> {
    val a=optJSONArray("pages") ?: return emptyList()
    return List(a.length()){a.getJSONObject(it)}
}
fun JSONObject.tables():List<Table> {
    val a=getJSONArray("tables")
    return List(a.length()){a.getJSONArray(it).table()}
}
data class ProfileSection(val title:String,val rows:Table)
data class Record(val rows:Table,val at:Long=System.currentTimeMillis(),val range:String="",val empty:Boolean=false,
    val sections:List<ProfileSection> = emptyList(), val period:GuardRange?=null, val source:String="")

enum class AttendanceMode(val title:String) { Period("Period"), Monthly("Monthly"), TillNow("Till now") }
data class AttendanceFilter(val mode:AttendanceMode=AttendanceMode.TillNow,val exclude:Boolean=false,
    val month:String=today().substring(3)){
    fun entering(previous:Module, next:Module) =
        if(next==Module.HOME || (next==Module.ATTENDANCE && previous!=next))
            copy(mode=AttendanceMode.TillNow) else this

    fun forGuard() = copy(mode=AttendanceMode.Period)

    fun label(start:String,end:String)=when(mode){
        AttendanceMode.Period->"$start – $end"
        AttendanceMode.Monthly->month
        AttendanceMode.TillNow->"Till now"
    }+if(exclude)" • Other subjects excluded" else " • All subjects"
}

fun Module.accepts(table:Table):Boolean {
    if(table.size<2 || table.first().size<2 || table.any{it.size!=table.first().size}) return false
    val header=table.first().joinToString(" ").lowercase()
    val pattern=when(this){
        Module.MARKS->"marks|mid.?[12]|grade|sgpa|cgpa|score"
        Module.TIMETABLE->"day|period|time|monday|mon\\b"
        Module.LIBRARY->"book|author|isbn|accession"
        Module.FEES->"amount|payment|fee"
        Module.ASSIGNMENTS,Module.PENDING->"assignment|due date|submission"
        Module.NOTICES->"notice|circular|announcement|title"
        Module.EXAMS,Module.TICKETS->"exam|paper|subject"
        Module.CALENDAR,Module.EVENTS->"event|date|holiday"
        Module.PROJECTS->"project|title"
        Module.TRANSPORT->"route|bus|stop"
        Module.PASSES->"pass|out time|in time"
        Module.BACKLOGS->"subject|paper|backlog"
        Module.RESOURCES,Module.LESSONS,Module.TOPICS,Module.REGISTER->"course|subject|topic|resource|lesson|faculty"
        else->return false
    }
    return Regex(pattern).containsMatchIn(header) && table.drop(1).all{row->row.count{it.isNotBlank()}>=2}
}
