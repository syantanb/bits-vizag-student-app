package com.example.live

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class GuardFile(val mime:String,val nameOnDisk:String) {
    PDF("application/pdf","BITS Attendance Guard.pdf"), CSV("text/csv","BITS Attendance Guard.csv"),
    BACKUP("application/octet-stream","BITS Attendance Guard.bitsbackup"),
    RESPONSE("application/json","ECAP captured attendance.json"), IMPORT("application/octet-stream","")
}

@Composable
internal fun AttendanceGuardScreen(vm:StudentPortalViewModel,u:Ui){
    val context=LocalContext.current
    val settings=vm.guardSettings
    val repository=remember { AttendanceGuardRepository.get(context) }
    var enabled by remember(u.roll) { mutableStateOf(settings.enabled(u.roll)) }
    var tab by remember(u.guardFocus) { mutableIntStateOf(if(u.guardFocus.isBlank())0 else 2) }
    var entries by remember(u.roll) { mutableStateOf(emptyList<GuardEntry>()) }
    var error by remember(u.roll) { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var visibleCount by remember(tab, u.roll) { mutableIntStateOf(12) }
    var generation by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var erase by remember { mutableStateOf(false) }
    var semesterIndex by remember { mutableIntStateOf(0) }
    var dateStart by remember { mutableStateOf("") }
    var dateEnd by remember { mutableStateOf("") }
    var interval by remember { mutableIntStateOf(0) }
    var firstId by remember { mutableStateOf("") }
    var secondId by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf<String?>(null) }
    var redact by remember { mutableStateOf(true) }
    var onlySelected by remember { mutableStateOf(false) }
    var yesterdayExport by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf(GuardFile.PDF) }
    var passwordDialog by remember { mutableStateOf<GuardFile?>(null) }
    var password by remember { mutableStateOf("") }
    var pendingPassword by remember { mutableStateOf<CharArray?>(null) }
    val scope=rememberCoroutineScope()
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(u.roll,u.records[Module.ATTENDANCE]?.at,u.guardStatus,u.busy,generation,enabled){
        if(u.roll.isBlank()) return@LaunchedEffect
        error=""
        try { entries=repository.entries(u.roll) } catch(e:Exception){
            if(e is CancellationException) throw e
            entries=emptyList()
            error="Evidence integrity check failed. Existing records are preserved."
        }
    }
    val focusedEntry=entries.firstOrNull { it.id==u.guardFocus }
    val semesters=entries.map { it.snapshot.semester }.distinct().reversed()
    val semester=semesters.getOrNull(semesterIndex)
    val filterDates=(dateStart.isBlank() || validDate(dateStart,"31/12/9999")) &&
        (dateEnd.isBlank() || validDate(dateEnd,"31/12/9999")) &&
        (dateStart.isBlank() || dateEnd.isBlank() || validDate(dateStart,dateEnd))
    val selected=entries.filter {
        it.snapshot.semester==semester && it.snapshot.range.exclude==u.filter.exclude &&
            (dateStart.isBlank() || validDate(dateStart,it.snapshot.range.to)) &&
            (dateEnd.isBlank() || validDate(it.snapshot.range.to,dateEnd))
    }
    val last=selected.lastOrNull()
    val first=selected.firstOrNull { it.id==firstId } ?: selected.dropLast(1).lastOrNull()
    val second=selected.firstOrNull { it.id==secondId } ?: last
    val lookup=remember(entries){entries.associateBy(GuardEntry::id)}
    val unresolved by produceState(0,entries){value=withContext(Dispatchers.Default){entries.count { entry ->
        !entry.acknowledged && lookup[entry.previousId]?.let { before ->
            AttendanceComparisonEngine.compare(before.snapshot,entry.snapshot,entry.recheck).any(GuardChange::alert)
        } == true
    }}}
    fun exportSelection(verified:List<GuardEntry>):List<GuardEntry>{
        val chosen=when{
            onlySelected -> listOfNotNull(focusedEntry ?: second)
            yesterdayExport -> {
                val now=selected.lastOrNull()
                val day=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply { add(java.util.Calendar.DATE,-1) }
                listOfNotNull(selected.lastOrNull{it.snapshot.day==today(day.timeInMillis)},now)
            }
            else -> selected
        }
        val ids=chosen.map(GuardEntry::id).toMutableSet()
        ids+=chosen.map(GuardEntry::previousId)
        return verified.filter { it.id in ids }
    }
    fun fileTask(task:suspend ()->Unit){
        if(busy) return
        busy=true
        message=""
        scope.launch {
            try { task(); generation++ } catch(e:Exception){
                if(e is CancellationException) throw e
                message="Operation failed. Check the file, passphrase and evidence integrity."
            } finally { busy=false }
        }
    }
    fun pdfIdentity()=if(redact)null else u.records[Module.PROFILE]?.rows
        ?.firstOrNull { it.first()=="Name" }?.last().orEmpty()+" · "+u.roll

    fun sharePdf(){
        fileTask {
            val records=exportSelection(repository.entries(u.roll))
            require(records.isNotEmpty())
            val uri=withContext(Dispatchers.IO){
                val folder=java.io.File(context.cacheDir,"guard-share").apply{mkdirs()}
                val previousFiles=folder.listFiles().orEmpty()
                for(old in previousFiles) if(System.currentTimeMillis()-old.lastModified()>86_400_000L) old.delete()
                val report=java.io.File.createTempFile("Attendance-report-",".pdf",folder)
                report.outputStream().use { AttendanceEvidenceExporter.pdf(it,records,pdfIdentity(),subject) }
                androidx.core.content.FileProvider.getUriForFile(context,context.packageName+".attendance-evidence",report)
            }
            val send=android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/pdf")
                .apply { clipData=android.content.ClipData.newRawUri("Attendance report",uri) }
                .putExtra(android.content.Intent.EXTRA_STREAM,uri)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(android.content.Intent.createChooser(send,"Share attendance report"))
        }
    }

    val save=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri=result.data?.data
        val secret=pendingPassword
        pendingPassword=null
        if(uri==null){secret?.fill('\u0000');return@rememberLauncherForActivityResult}
        val kind=file
        fileTask {
            try {
                val verified=repository.entries(u.roll)
                val records=exportSelection(verified)
                require(kind==GuardFile.BACKUP || records.isNotEmpty())
                withContext(Dispatchers.IO){
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        when(kind){
                            GuardFile.PDF -> AttendanceEvidenceExporter.pdf(out,records,pdfIdentity(),subject)
                            GuardFile.CSV -> AttendanceEvidenceExporter.csv(out,records,subject)
                            GuardFile.BACKUP -> out.write(repository.backup(u.roll,requireNotNull(secret)))
                            GuardFile.RESPONSE -> out.write(org.json.JSONArray(records.map { entry ->
                                org.json.JSONObject().put("id",entry.id).put("type","SANITIZED_PORTAL_RESPONSE")
                                    .put("snapshot",org.json.JSONArray(entry.snapshot.canonical()))
                                    .put("historical",entry.recheck?.let { org.json.JSONArray(it.canonical()) })
                            }).toString(2).encodeToByteArray())
                            else -> error("Unexpected export")
                        }
                    } ?: error("Could not open destination")
                }
                message="Evidence saved to the selected location."
            } finally { secret?.fill('\u0000') }
        }
    }
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val secret=pendingPassword
        pendingPassword=null
        if(uri==null || secret==null){
            secret?.fill('\u0000')
            return@rememberLauncherForActivityResult
        }
        fileTask {
            try {
                val bytes=withContext(Dispatchers.IO){
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val output=java.io.ByteArrayOutputStream()
                        val buffer=ByteArray(16384)
                        while(true){
                            val read=input.read(buffer)
                            if(read<0) break
                            require(output.size()+read <= 64*1024*1024)
                            output.write(buffer,0,read)
                        }
                        output.toByteArray()
                    } ?: error("Could not open backup")
                }
                repository.restore(u.roll,secret,bytes)
                message="Backup verified. Existing records and duplicates were preserved."
            } finally { secret.fill('\u0000') }
        }
    }
    fun saveFile(kind:GuardFile){
        file=kind
        save.launch(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType(kind.mime)
            .putExtra(android.content.Intent.EXTRA_TITLE,kind.nameOnDisk))
    }

    SectionTitle("Attendance Guard")
    Segments(listOf("Overview","History","Changes","Evidence"),tab){tab=it}
    if(!enabled) Panel {
        Text("Save verified attendance history",fontWeight=FontWeight.Bold)
        Text("Attendance Guard stores verified Period reports in an encrypted vault on this device. History starts when you enable it. Signing out locks your vault to your account.")
        Button({
            settings.enable(u.roll,true)
            enabled=true
            scheduleGuard(context,true)
            if(Build.VERSION.SDK_INT>=33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("Enable Attendance Guard") }
    }
    if(error.isNotEmpty()) Text(error,color=palette.error)
    if(message.isNotEmpty()) Text(message)
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(tab==0){
        Panel {
            Text(if(enabled)"History preservation enabled" else "History preservation paused",fontWeight=FontWeight.Bold)
            Text(u.guardStatus.ifBlank { "Refresh attendance to check ECAP." })
            val current=last?.snapshot
            val yesterday=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply { add(java.util.Calendar.DATE,-1) }
            val previous=selected.lastOrNull { it.snapshot.day==today(yesterday.timeInMillis) }?.snapshot
            if(current!=null){
                Text("Latest verified record",fontWeight=FontWeight.Bold)
                Text(AttendanceEvidenceExporter.counts(current.count))
                Text(current.range.from+" – "+current.range.to)
                Text("Last successful retrieval "+guardTime(current.retrieved))
            }
            Text("Yesterday  "+(previous?.let { AttendanceEvidenceExporter.counts(it.count) } ?: "No verified snapshot"))
            if(current?.count?.percent!=null && previous?.count?.percent!=null)
                Text(String.format(java.util.Locale.US,"%+.2f percentage points",current.count.percent!!-previous.count.percent!!))
            Text("$unresolved unresolved comparisons")
            if(settings.hours>0 && enabled){
                if(settings.lastSync>0) {
                    val due=settings.lastSync+settings.hours*3_600_000L
                    Text(if(System.currentTimeMillis()>=due)"Synchronization due" else "Next interval estimate "+guardTime(due))
                }
                Text("Scheduled reminders open the app for authenticated sync. Android and HyperOS can delay reminders.")
            }
            if(u.live){
                PrimaryAction("Refresh attendance",Icons.Outlined.Refresh,!u.busy){vm.open(Module.ATTENDANCE)}
                if(enabled && last!=null && settings.historical)
                    TextButton(vm::recheckGuard,enabled=!u.busy){Text("Recheck saved date range")}
            }
        }
        TextButton({showSettings=!showSettings}){Text("Attendance Guard settings")}
        if(showSettings) Panel {
            Text("Automatic reminders")
            val hours=listOf(3,6,12,24,0)
            var hourIndex by remember { mutableIntStateOf(hours.indexOf(settings.hours).coerceAtLeast(0)) }
            Segments(listOf("3 h","6 h","12 h","Daily","Manual"),hourIndex){
                hourIndex=it
                settings.hours=hours[it]
                scheduleGuard(context,enabled)
            }
            var time by remember { mutableStateOf(settings.dailyHour.toString()) }
            OutlinedTextField(time,{time=it},label={Text("Preferred daily hour in IST, 0–23")},singleLine=true)
            TextButton({
                settings.dailyHour=time.toInt()
                scheduleGuard(context,enabled)
                message="Daily reminder time saved."
            },enabled=time.toIntOrNull() in 0..23){Text("Save daily hour")}
            GuardSwitch("Historical date-range verification",settings.historical){settings.historical=it}
            GuardSwitch("Wi-Fi or unmetered reminders",settings.wifi){settings.wifi=it;scheduleGuard(context,enabled)}
            GuardSwitch("Discrepancy alerts",settings.alerts){settings.alerts=it}
            GuardSwitch("Below 75% alerts",settings.thresholds){settings.thresholds=it}
            GuardSwitch("Synchronization reminders",settings.reminders){settings.reminders=it;scheduleGuard(context,enabled)}
            Text("Evidence uses validated attendance rows. Reports can redact student identity. Uninstalling may erase the local vault.")
            Text("On HyperOS, check app notifications, background data, battery restrictions and Background autostart if reminders are delayed.")
            Text("Record data size before encryption  "+entries.sumOf{it.encode().encodeToByteArray().size}+" bytes",style=type.bodySmall)
            if(Build.VERSION.SDK_INT>=33) TextButton({permission.launch(Manifest.permission.POST_NOTIFICATIONS)}){Text("Enable notifications")}
            if(enabled) TextButton({settings.enable(u.roll,false);enabled=false;scheduleGuard(context,false)}){Text("Pause history capture")}
            TextButton({erase=true},enabled=!busy && entries.isNotEmpty()){Text("Delete this account’s attendance history",color=palette.error)}
        }
    }
    if(tab==1 || tab==3){
        Panel {
            Text(if(u.filter.exclude)"Other subjects excluded" else "All subjects")
            if(semesters.size>1) GuardChoice("Semester",semesters,semesterIndex){semesterIndex=it}
            AdaptiveColumns(142, first={
                OutlinedTextField(dateStart,{dateStart=it},Modifier.fillMaxWidth(),label={Text("From date")},placeholder={Text("DD/MM/YYYY")},singleLine=true)
            }, second={
                OutlinedTextField(dateEnd,{dateEnd=it},Modifier.fillMaxWidth(),label={Text("To date")},placeholder={Text("DD/MM/YYYY")},singleLine=true)
            })
            if(!filterDates) Text("Enter a valid date range in DD/MM/YYYY.",color=palette.error)
            val codes=selected.flatMap { it.snapshot.subjects }.distinctBy(Subject::key)
            GuardChoice("Subject",listOf("Every subject")+codes.map(Subject::name),codes.indexOfFirst{it.key==subject}+1){
                subject=codes.getOrNull(it-1)?.key
            }
        }
    }
    if(tab==1 && filterDates){
        Panel {
            Segments(listOf("Daily","Weekly","Monthly"),interval){interval=it}
            val rangeStart=last?.snapshot?.range?.from
            val ordered=remember(selected,rangeStart){selected.filter { it.snapshot.range.from==rangeStart }
                .sortedBy { it.snapshot.retrieved }}
            val points=remember(ordered,interval,subject){ordered.groupBy {
                val date=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata")).apply { timeInMillis=it.snapshot.retrieved }
                when(interval){
                    1 -> date.get(java.util.Calendar.YEAR).toString()+"-"+date.get(java.util.Calendar.WEEK_OF_YEAR)
                    2 -> it.snapshot.day.substring(3)
                    else -> it.snapshot.day
                }
            }.values.mapNotNull { group ->
                val a=group.last().snapshot
                val percent=if(subject==null) a.count.percent else a.subjects.firstOrNull { it.key==subject }?.count?.percent
                percent?.let { TrendPoint(a.retrieved,it,a.day) }
            }}
            if(rangeStart!=null) Text("Compatible reports since $rangeStart · latest reading per period",style=type.bodySmall)
            AttendanceTrend(points)
            if(points.isNotEmpty()){
                var showReadings by remember { mutableStateOf(false) }
                TextButton({showReadings=!showReadings}){Text(if(showReadings)"Hide readings" else "Show readings table")}
                if(showReadings) ReportTable(listOf("Reading date","Attendance"),
                    points.asReversed().map { listOf(it.label,guardPercent(it.percent)) })
            }
        }
        if(selected.isEmpty()) Text("No verified snapshots for these filters.")
        selected.takeLast(visibleCount).asReversed().forEach { entry ->
            Panel {
                Text(guardTime(entry.snapshot.retrieved),fontWeight=FontWeight.Bold)
                Text(entry.snapshot.range.from+" – "+entry.snapshot.range.to+" · Saved verified record")
                Text(AttendanceEvidenceExporter.counts(entry.snapshot.count))
                Row {
                    TextButton({firstId=entry.id}){Text(if(first?.id==entry.id)"Earlier selected" else "Set earlier")}
                    TextButton({secondId=entry.id}){Text(if(second?.id==entry.id)"Later selected" else "Set later")}
                }
            }
        }
        if(selected.size>visibleCount) TextButton({visibleCount+=12}){Text("Show earlier snapshots")}
        if(first!=null && second!=null && first.id!=second.id) {
            SectionTitle("Snapshot comparison")
            GuardComparison(first,second,second.recheck.takeIf { second.previousId==first.id })
        }
    }
    if(tab==2){
        val comparisons=if(focusedEntry!=null) listOf(focusedEntry)+entries.asReversed().filter { it.id!=focusedEntry.id } else entries.asReversed()
        if(comparisons.none { it.previousId in lookup }) Text("A second compatible refresh is needed to compare records.")
        comparisons.take(visibleCount).forEach { entry ->
            lookup[entry.previousId]?.let { earlier ->
                GuardComparison(earlier,entry,entry.recheck)
                val alert=AttendanceComparisonEngine.compare(earlier.snapshot,entry.snapshot,entry.recheck).any(GuardChange::alert)
                if(alert && !entry.acknowledged) TextButton({fileTask { repository.acknowledge(u.roll,entry.id);message="Comparison acknowledged." }}){
                    Text("Acknowledge comparison")
                }
            }
        }
    }
        if(tab==2 && entries.size>visibleCount) TextButton({visibleCount+=12}){Text("Show earlier comparisons")}
    if(tab==3){
        Panel {
            Text(if(error.isBlank())"SHA-256 chain verified" else "Integrity warning",fontWeight=FontWeight.Bold)
            Text("SHA-256 checks local integrity. Timestamps come from the device. The captured rows and exports carry no college certification.")
            GuardSwitch("Redact student identity in PDF",redact){redact=it}
            GuardSwitch("Selected comparison only",onlySelected){onlySelected=it;if(it)yesterdayExport=false}
            GuardSwitch("Yesterday and latest record",yesterdayExport){yesterdayExport=it;if(it)onlySelected=false}
            val exportable=filterDates && selected.isNotEmpty() && error.isBlank() && !busy
            PrimaryAction("Export PDF",Icons.Outlined.Download,exportable){saveFile(GuardFile.PDF)}
            OutlinedButton(::sharePdf,enabled=exportable){Text("Share PDF")}
            OutlinedButton({saveFile(GuardFile.CSV)},enabled=exportable){Text("Export CSV")}
            OutlinedButton({saveFile(GuardFile.RESPONSE)},enabled=exportable){Text("Export captured portal rows")}
            OutlinedButton({passwordDialog=GuardFile.BACKUP},enabled=Build.VERSION.SDK_INT>=26 && entries.isNotEmpty() && error.isBlank() && !busy){Text("Export encrypted backup")}
            if(Build.VERSION.SDK_INT<26) Text("Encrypted backup and restore require Android 8 or newer.")
            OutlinedButton({passwordDialog=GuardFile.IMPORT},enabled=Build.VERSION.SDK_INT>=26 && !busy){Text("Import encrypted backup")}
            Text("Original downloadable reports and screenshots are available through ECAP where offered. The vault preserves sanitized rendered rows.")
        }
        selected.takeLast(visibleCount).asReversed().forEach { entry ->
            Panel {
                Text("Sanitized portal response",fontWeight=FontWeight.Bold)
                Text(guardTime(entry.snapshot.retrieved)+" · "+entry.snapshot.source)
                Text("Evidence ID "+entry.id,style=type.bodySmall)
                Text("SHA-256 "+entry.hash,style=type.bodySmall)
                if(entry.recheck!=null) Text("Historical evidence "+entry.recheckId,style=type.bodySmall)
            }
        }
    }
    if(tab==3 && selected.size>visibleCount) TextButton({visibleCount+=12}){Text("Show earlier evidence")}
    if(erase) AlertDialog(onDismissRequest={erase=false},title={Text("Permanently delete attendance history?")},
        text={Text("Every locally saved snapshot and comparison for this account will be removed.")},
        confirmButton={TextButton({erase=false;fileTask { repository.erase(u.roll);message="History deleted." }}){Text("Delete history")}},
        dismissButton={TextButton({erase=false}){Text("Cancel")}})
    passwordDialog?.let { kind ->
        AlertDialog(onDismissRequest={passwordDialog=null;password=""},title={Text("Backup passphrase")},
            text={OutlinedTextField(password,{password=it},label={Text("At least 12 characters")},
                singleLine=true,visualTransformation=PasswordVisualTransformation())},
            confirmButton={TextButton({
                pendingPassword=password.toCharArray()
                password=""
                passwordDialog=null
                if(kind==GuardFile.IMPORT) load.launch(arrayOf("*/*")) else saveFile(kind)
            },enabled=password.length>=12){Text("Continue")}},
            dismissButton={TextButton({passwordDialog=null;password=""}){Text("Cancel")}})
    }
}

@Composable private fun GuardComparison(before:GuardEntry,after:GuardEntry,recheck:GuardSnapshot?){
    val changes=AttendanceComparisonEngine.compare(before.snapshot,after.snapshot,recheck)
    Panel {
        Text(guardTime(after.snapshot.retrieved),fontWeight=FontWeight.Bold)
        Text("Earlier "+AttendanceEvidenceExporter.counts(before.snapshot.count))
        Text("Later "+AttendanceEvidenceExporter.counts(after.snapshot.count))
        if(recheck!=null) Text("Exact range rechecked "+guardTime(recheck.retrieved))
        var showCounts by remember(before.id, after.id) { mutableStateOf(false) }
        TextButton({showCounts=!showCounts}) { Text(if(showCounts)"Hide count comparison" else "Show count comparison") }
        if(showCounts) {
            val reports=listOf("Earlier" to before.snapshot, "Later" to after.snapshot) +
                listOfNotNull(recheck?.let { "Exact-range recheck" to it })
            ReportTable(listOf("Report","Held","Attended","Missed","Calculated %"),reports.map { (label,snapshot) ->
                val count=snapshot.count
                listOf(label,count.total.toString(),count.attended.toString(),
                    (count.total-count.attended).toString(),guardPercent(count.percent))
            })
        }
        changes.forEach { item ->
            HorizontalDivider()
            Text(item.type.title(),color=if(item.alert) palette.error else palette.onSurface,fontWeight=FontWeight.SemiBold)
            Text(when(item.verification){
                GuardVerification.EXACT_RANGE -> "Same historical range verified with ECAP"
                GuardVerification.POTENTIAL -> "Potential discrepancy. Historical verification unavailable."
                GuardVerification.OBSERVED -> "Observed across the selected reports"
                GuardVerification.UNAVAILABLE -> "Evidence does not support a direct comparison"
            },style=type.bodySmall)
            if(item.subject.isNotBlank()) Text(item.subject+" · "+item.before.ifBlank{"—"}+" → "+item.after.ifBlank{"—"})
        }
        Text("Evidence "+before.id+" → "+after.id,style=type.bodySmall)
    }
}

@Composable private fun GuardChoice(label:String,items:List<String>,selected:Int,onSelect:(Int)->Unit){
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({open=true}){Text(label+" · "+items.getOrElse(selected){items.first()})}
        DropdownMenu(open,{open=false}){
            items.forEachIndexed { index,item -> DropdownMenuItem(text={Text(item)},onClick={open=false;onSelect(index)}) }
        }
    }
}

@Composable private fun GuardSwitch(label:String,initial:Boolean,onChange:(Boolean)->Unit){
    var value by remember(initial) { mutableStateOf(initial) }
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Text(label,Modifier.weight(1f))
        Switch(value,{value=it;onChange(it)})
    }
}
