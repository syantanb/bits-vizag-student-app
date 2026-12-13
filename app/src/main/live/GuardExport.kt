package com.example.live

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal fun guardTime(time: Long, zone: String = "Asia/Kolkata") =
    SimpleDateFormat("dd MMM yyyy HH:mm:ss z", Locale.US).apply {
        timeZone = TimeZone.getTimeZone(zone)
    }.format(Date(time))

internal fun guardPercent(value: Double?) = value?.let { String.format(Locale.US, "%.2f%%", it) } ?: "No classes held"
internal fun GuardChangeType.title() = name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
internal fun csvField(value: String): String {
    val protected = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@') && value.toDoubleOrNull()==null)
        "'"+value else value
    return "\"" + protected.replace("\"", "\"\"") + "\""
}

internal object AttendanceEvidenceExporter {
    fun csv(output: OutputStream, entries: List<GuardEntry>, subject: String?) {
        output.bufferedWriter().use { writer ->
            fun row(vararg columns: String) {
                writer.write(columns.joinToString(",") { csvField(it) })
                writer.write("\r\n")
            }
            row("Evidence ID","Report kind","Semester","From","To","Retrieved UTC","Retrieved IST","Excludes other subjects",
                "Subject code","Subject","Held","Attended","Absent","ECAP percentage","Calculated percentage","Source",
                "Evidence SHA-256","Chain SHA-256")
            for(entry in entries){
                val snapshots = listOf(entry.id to entry.snapshot) + listOfNotNull(entry.recheck?.let { entry.recheckId.orEmpty() to it })
                for((id,snapshot) in snapshots){
                    for (item in snapshot.subjects.filter { subject==null || it.key==subject }) {
                        row(id,if(id==entry.id)"Current at retrieval" else "Historical recheck",
                            snapshot.semester,snapshot.range.from,snapshot.range.to,guardTime(snapshot.retrieved,"UTC"),
                            guardTime(snapshot.retrieved),snapshot.range.exclude.toString(),item.code,item.name,
                            item.count.total.toString(),item.count.attended.toString(),(item.count.total-item.count.attended).toString(),
                            item.portalPercent?.toString().orEmpty(),guardPercent(item.count.percent),snapshot.source,
                            digest(snapshot.canonical()),entry.hash)
                    }
                }
            }
        }
    }

    fun pdf(output: OutputStream, entries: List<GuardEntry>, identity: String?, subject: String?) {
        val document=PdfDocument()
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            var number = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(595,842,number).create())
            var y = 46f
            fun nextPage() {
                document.finishPage(page)
                number++
                page = document.startPage(PdfDocument.PageInfo.Builder(595,842,number).create())
                y = 46f
            }
            fun text(value: String, size: Float = 10f, heading: Boolean = false) {
                paint.color = if(heading) Color.rgb(10,46,92) else Color.rgb(33,43,60)
                paint.textSize = size
                paint.typeface = if(heading) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                var remaining = value
                do {
                    if(y>795) nextPage()
                    val length = paint.breakText(remaining,true,501f,null).coerceAtLeast(1)
                    page.canvas.drawText(remaining.take(length),47f,y,paint)
                    y += size+6
                    remaining = remaining.drop(length).trimStart()
                } while(remaining.isNotEmpty())
            }
            text("BITS Vizag",21f,true)
            text("Attendance History and Discrepancy Report",17f,true)
            text("App-generated report. College certification does not apply.")
            text("Generated " + guardTime(System.currentTimeMillis()))
            text(identity ?: "Student identity redacted")
            text("Local integrity verified at export. Device time and source authenticity are not independently certified.")
            text("A discrepancy describes a change in records. It cannot identify who changed them or why.")
            y += 15f
            entries.groupBy { Triple(it.snapshot.semester,it.snapshot.range.from,it.snapshot.range.exclude) }.values.forEach { group ->
                val points=group.mapNotNull { it.snapshot.count.percent }
                if(points.size>=2){
                    if(y>700) nextPage()
                    text("Attendance trend · "+group.first().snapshot.semester,12f,true)
                    paint.color=Color.rgb(21,86,207)
                    paint.strokeWidth=2f
                    val start=y
                    points.zipWithNext().forEachIndexed { i,(a,b) ->
                        val step=490f/(points.size-1)
                        page.canvas.drawLine(50f+i*step,start+55f*(1-a/100).toFloat(),
                            50f+(i+1)*step,start+55f*(1-b/100).toFloat(),paint)
                    }
                    y+=70f
                }
            }
            for(entry in entries){
                if(y>710) nextPage()
                text("Snapshot "+entry.snapshot.range.from+" to "+entry.snapshot.range.to,13f,true)
                text("Evidence ID "+entry.id)
                text("Chain SHA-256 "+entry.hash)
                text("Previous snapshot ID "+entry.previousId.ifBlank { "Baseline" })
                val snapshots = listOf("Current at retrieval" to entry.snapshot) +
                    listOfNotNull(entry.recheck?.let { "Historical recheck "+entry.recheckId to it })
                for((label,snapshot) in snapshots){
                    text(label,11f,true)
                    text(snapshot.semester+" · "+guardTime(snapshot.retrieved)+" · "+if(snapshot.range.exclude)"Other subjects excluded" else "All subjects")
                    text("Range "+snapshot.range.from+" to "+snapshot.range.to+" · "+snapshot.source)
                    text("Evidence SHA-256 "+digest(snapshot.canonical()))
                    text("Overall "+counts(snapshot.count))
                    text("Subject / Held · Attended · Absent · ECAP % · Calculated %",10f,true)
                    snapshot.subjects.filter { subject==null || it.key==subject }.forEach { item ->
                        text(listOf(item.code,item.name).filter(String::isNotBlank).joinToString(" · ")+" / "+
                            item.count.total+" · "+item.count.attended+" · "+(item.count.total-item.count.attended)+
                            " · "+(item.portalPercent?.toString() ?: "—")+" · "+guardPercent(item.count.percent))
                    }
                }
                val previous=entries.firstOrNull { it.id==entry.previousId }
                if(previous!=null) AttendanceComparisonEngine.compare(previous.snapshot,entry.snapshot,entry.recheck).forEach { change ->
                    if(subject==null || entry.snapshot.subjects.any { it.key==subject && it.name==change.subject })
                        text(change.type.title()+" · "+change.verification.name+" · "+change.subject+" · "+change.before+" → "+change.after)
                }
                y += 18f
            }
            document.finishPage(page)
            document.writeTo(output)
        } finally { document.close() }
    }

    fun counts(value: Count) = "${value.attended} attended · ${value.total} held · ${value.total-value.attended} absent · ${guardPercent(value.percent)}"
}
