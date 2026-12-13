package com.example.live

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import java.util.Locale

private fun String.displayName()=lowercase(Locale.ENGLISH).split(" ").joinToString(" "){it.replaceFirstChar(Char::titlecase)}

@Composable
fun Home(vm: StudentPortalViewModel, u: Ui) {
    val profile = u.records[Module.PROFILE]?.takeIf { Module.PROFILE in u.fresh }
    if (profile != null) {
        fun field(label: String) = profile.rows.firstOrNull { it.first().equals(label, true) }?.last()
        val name = field("Name")?.displayName() ?: u.roll
        val attendance = u.records[Module.ATTENDANCE]?.takeIf { Module.ATTENDANCE in u.fresh }
        AdaptiveColumns(350, first = {
            CampusBanner(name, listOfNotNull(field("Course"), field("Semester")).joinToString("  •  "), u.roll)
            val metrics = listOf("SGPA", "CGPA").mapNotNull { label -> field(label)?.let { label to it } }
            if (metrics.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                metrics.forEach { (label, value) ->
                    Surface(
                        { vm.open(Module.MARKS) }, Modifier.weight(1f), enabled = !u.busy, shape = rounded,
                        border = BorderStroke(1.dp, palette.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(label, style = type.labelMedium, color = palette.onSurfaceVariant)
                            Text(value, style = type.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }, second = {
            if (attendance != null && !attendance.empty) {
                Appear { AttendanceCard(attendance) { vm.open(Module.ATTENDANCE) } }
                Stamp(attendance, true)
            } else if (!u.busy) {
                if (attendance?.empty == true) Text("No attendance records for this range.")
                PrimaryAction("View attendance", Icons.Outlined.DonutLarge) { vm.open(Module.ATTENDANCE) }
            }
        })
    }
    ListAction("Attendance Guard", Icons.Outlined.Shield, "Saved reports and change history", !u.busy) {
        vm.showGuard(true)
        vm.open(Module.ATTENDANCE)
    }
    SectionTitle("Quick access")
    val links = listOf(Module.PROFILE, Module.MARKS, Module.CALENDAR, Module.ASSIGNMENTS, Module.LIBRARY, Module.MORE)
        .filter { it == Module.MORE || it in u.modules }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = (maxWidth.value / (106 * fontScale)).toInt().coerceIn(1, 4)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            links.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { item ->
                        Surface(
                            { vm.open(item) }, Modifier.weight(1f), enabled = !u.busy, shape = control,
                            border = BorderStroke(1.dp, palette.outlineVariant)
                        ) {
                            Column(
                                Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(item.symbol(), null, tint = palette.primary, modifier = Modifier.size(25.dp))
                                Text(if (item == Module.CALENDAR) "Calendar" else item.title,
                                    style = type.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (profile != null && Module.ATTENDANCE !in u.fresh) Stamp(profile, true)
}

@Composable fun More(vm:StudentPortalViewModel,u:Ui,portal:(String)->Unit){
    var query by remember{mutableStateOf("")}
    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),shape=control,singleLine=true,
        placeholder={Text("Search records and services")},leadingIcon={Icon(Icons.Outlined.Search,null)},
        trailingIcon={if(query.isNotEmpty()) IconButton({query=""}){Icon(Icons.Outlined.Close,"Clear search")}})
    if(query.isBlank()) PrimaryAction("Full live ECAP portal",Icons.AutoMirrored.Outlined.OpenInNew,!u.busy){portal("")}
    val native=(listOf(Module.SETTINGS)+Module.entries.drop(5).dropLast(1).filter{it in u.modules})
        .filter{it.title.contains(query.trim(),true) || (it==Module.SETTINGS && "settings".contains(query.trim(),true))}
    val menu=u.menu.filter{it.contains(query.trim(),true)}
    if(native.isNotEmpty()){
        SectionTitle("Student records")
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            native.forEach{item->
                val form=if(item in listOf(Module.EXAMS,Module.LESSONS,Module.TOPICS,Module.PROJECTS,Module.RESOURCES))
                    u.menu.firstOrNull{it.lowercase().replace(Regex("[^a-z0-9]"),"") in item.keys} else null
                ListAction(item.title,item.symbol(),when{
                    item==Module.SETTINGS->"Theme, refresh and sign out"
                    form!=null->"Choose filters on the live ECAP page"
                    else->null
                },!u.busy){if(form!=null) portal(form) else vm.open(item)}
            }
        }
    }
    if(menu.isNotEmpty()){
        SectionTitle("Live portal menu",menu.size.toString()+" pages")
        Text("Opens inside the app using your current ECAP session.",style=type.bodyMedium,color=palette.onSurfaceVariant)
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            menu.forEach{label->
                ListAction(label.displayName(),Icons.AutoMirrored.Outlined.OpenInNew,enabled=!u.busy){portal(label)}
            }
        }
    }
    if(menu.isEmpty() && native.isEmpty()) Text("No matching records or services.")
}

@Composable fun Detail(label:String,value:String){
    Column(verticalArrangement=Arrangement.spacedBy(3.dp)){
        Text(label,color=palette.onSurfaceVariant,style=type.labelMedium)
        Text(value.ifBlank{"—"},fontWeight=FontWeight.Medium,style=type.bodyLarge)
    }
}

@Composable fun Profile(record:Record){
    Panel { record.rows.forEach{Detail(it.first(),it.last())} }
    if(record.sections.isNotEmpty()) SectionTitle("Profile details")
    record.sections.forEach{section->
        var expanded by remember(section.title,record.at){mutableStateOf(false)}
        val rotation by animateFloatAsState(if(expanded)180f else 0f,label="Expand section")
        Surface(Modifier.fillMaxWidth(),shape=rounded,border=BorderStroke(1.dp,palette.outlineVariant)){
            Column{
                Row(Modifier.fillMaxWidth().clickable{expanded=!expanded}.padding(17.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(section.title,Modifier.weight(1f),style=type.titleMedium,fontWeight=FontWeight.Bold)
                    Icon(Icons.Outlined.ExpandMore,if(expanded)"Hide" else "Show",Modifier.rotate(rotation),tint=palette.primary)
                }
                AnimatedVisibility(expanded){
                    val scroll=rememberScrollState()
                    Column(Modifier.padding(start=17.dp,end=17.dp,bottom=17.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                        section.rows.forEach{row->
                            HorizontalDivider()
                            when(row.size){
                                1->Text(row.first(),style=type.titleMedium,color=palette.primary)
                                2->Detail(row.first(),row.last())
                                else->Row(Modifier.horizontalScroll(scroll)){
                                    row.forEach{Text(it,Modifier.width(112.dp).padding(end=8.dp),style=type.bodyMedium)}
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
