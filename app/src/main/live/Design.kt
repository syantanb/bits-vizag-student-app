package com.example.live

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.*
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
import java.text.DateFormat
import java.util.Date

val Navy=Color(0xFF0A2E5C)
val Royal=Color(0xFF1C64F2)
val Gold=Color(0xFFFBBF24)
val palette:ColorScheme @Composable get()=MaterialTheme.colorScheme
val type:Typography @Composable get()=MaterialTheme.typography
val rounded=RoundedCornerShape(24.dp)
val control=RoundedCornerShape(14.dp)

@Composable fun Appear(content:@Composable ()->Unit){
    val enter=remember{MutableTransitionState(false).also{it.targetState=true}}
    AnimatedVisibility(enter,enter=fadeIn(tween(230))+slideInVertically(tween(300)){minOf(it/10,48)}){
        content()
    }
}

@Composable fun Panel(content:@Composable ColumnScope.()->Unit){
    Surface(Modifier.fillMaxWidth(),shape=rounded,color=palette.surface,
        border=BorderStroke(1.dp,palette.outlineVariant.copy(alpha=.75f)),shadowElevation=1.dp){
        Column(Modifier.padding(17.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
    }
}

@Composable fun PrimaryAction(label:String,icon:ImageVector,enabled:Boolean=true,onClick:()->Unit){
    val source=remember{MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed) .976f else 1f,spring(stiffness=550f),label="Button press")
    Button(onClick,Modifier.fillMaxWidth().heightIn(min=54.dp).scale(scale),shape=control,
        colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF1556CF),contentColor=Color.White),
        enabled=enabled,interactionSource=source){
        Text(label,fontSize=15.sp,fontWeight=FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Icon(icon,null,Modifier.size(20.dp))
    }
}

@Composable fun IconTile(icon:ImageVector,tint:Color=palette.primary,fill:Color=palette.primaryContainer){
    Box(Modifier.size(42.dp).background(fill,RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
        Icon(icon,null,Modifier.size(22.dp),tint=tint)
    }
}

@Composable fun SectionTitle(title:String,detail:String?=null){
    Row(Modifier.fillMaxWidth().padding(top=3.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.width(4.dp).height(19.dp).background(Gold,CircleShape))
        Spacer(Modifier.width(9.dp))
        Text(title,Modifier.weight(1f),style=type.titleLarge,fontWeight=FontWeight.Bold)
        if(detail!=null) Text(detail,style=type.labelMedium,color=palette.onSurfaceVariant)
    }
}

@Composable fun ListAction(title:String,icon:ImageVector,detail:String?=null,enabled:Boolean=true,onClick:()->Unit){
    Surface(onClick,Modifier.fillMaxWidth(),shape=control,enabled=enabled,color=palette.surface,
        border=BorderStroke(1.dp,palette.outlineVariant.copy(alpha=.75f))){
        Row(Modifier.padding(horizontal=13.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)){
            IconTile(icon)
            Column(Modifier.weight(1f)){
                Text(title,style=type.titleMedium,fontWeight=FontWeight.SemiBold)
                if(detail!=null) Text(detail,style=type.bodySmall,color=palette.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight,null,tint=palette.onSurfaceVariant)
        }
    }
}

fun Module.symbol()=with(Icons.Outlined){when(this@symbol){
    Module.HOME->Home
    Module.ATTENDANCE->DonutLarge
    Module.ACADEMICS->School
    Module.TIMETABLE->CalendarMonth
    Module.MORE->GridView
    Module.SETTINGS->Settings
    Module.PROFILE->Badge
    Module.MARKS->BarChart
    Module.HISTORY->History
    Module.BACKLOGS->Checklist
    Module.EXAMS->Icons.AutoMirrored.Outlined.EventNote
    Module.ASSIGNMENTS,Module.PENDING->Icons.AutoMirrored.Outlined.Assignment
    Module.LIBRARY->LocalLibrary
    Module.CALENDAR->Event
    Module.RESOURCES->FolderOpen
    Module.LESSONS,Module.TOPICS->Icons.AutoMirrored.Outlined.MenuBook
    Module.PROJECTS->WorkOutline
    else->Description
}}

@Composable
fun Segments(labels: List<String>, current: Int, enabled: Boolean = true, choose: (Int) -> Unit) {
    if (labels.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth().background(palette.surfaceVariant, control).padding(4.dp)) {
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = (maxWidth.value / (64 * fontScale)).toInt().coerceIn(1, labels.size)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            labels.indices.chunked(columns).forEach { indices ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    indices.forEach { index ->
                        val active = index == current
                        val fill by animateColorAsState(
                            if (active) palette.surface else Color.Transparent, tween(180), label = "Selection"
                        )
                        Surface(
                            onClick = { choose(index) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            enabled = enabled, shape = RoundedCornerShape(11.dp), color = fill,
                            shadowElevation = if (active) 1.dp else 0.dp
                        ) {
                            Box(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    labels[index], style = type.labelLarge,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    color = if (active) palette.primary else palette.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = 0.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable fun Masthead(u:Ui,theme:Int,setTheme:(Int)->Unit){
    var picker by remember{mutableStateOf(false)}
    Surface(color=palette.surface){
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).fillMaxWidth()){
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=9.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Box(Modifier.size(48.dp).background(palette.secondaryContainer,CircleShape),contentAlignment=Alignment.Center){
                    Image(painterResource(R.drawable.bits_vizag_crest), "BITS Vizag emblem", Modifier.size(40.dp))
                }
                Column(Modifier.weight(1f)){
                    Text("BITS VIZAG",fontWeight=FontWeight.Bold,letterSpacing=1.sp,fontSize=19.sp,lineHeight=22.sp)
                    Text("Student Portal",color=palette.onSurfaceVariant,style=type.labelMedium)
                }
                if(u.live) Row(Modifier.background(palette.tertiaryContainer,CircleShape).padding(horizontal=10.dp,vertical=6.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(7.dp).background(palette.tertiary,CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text("ECAP",color=palette.onTertiaryContainer,style=type.labelMedium)
                }
                FilledTonalIconButton({picker=true},Modifier.size(48.dp),shape=control){
                    Icon(listOf(Icons.Outlined.BrightnessAuto,Icons.Outlined.LightMode,Icons.Outlined.DarkMode)[theme],"Change theme")
                }
            }
            Box(Modifier.fillMaxWidth().height(2.dp).background(Brush.horizontalGradient(listOf(Navy,Royal,Gold))))
        }
    }
    if(picker) AlertDialog(onDismissRequest={picker=false},title={Text("Appearance")},text={
        Segments(listOf("System","Light","Dark"),theme){setTheme(it);picker=false}
    },confirmButton={TextButton({picker=false}){Text("Close")}})
}

@Composable fun CampusBanner(heading:String,description:String,kicker:String){
    Box(Modifier.fillMaxWidth().heightIn(min=212.dp).clip(rounded).background(Navy),contentAlignment=Alignment.BottomStart){
        Image(painterResource(R.drawable.campus),null,Modifier.matchParentSize(),
            contentScale=ContentScale.Crop,alignment=Alignment.Center)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
            Color.Transparent,Color.Transparent,Navy.copy(.10f),Color(0xDB041E43),Color(0xFF041E43)))))
        Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=17.dp)){
            Spacer(Modifier.height(96.dp))
            Row(verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.width(22.dp).height(3.dp).background(Gold,CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(kicker,color=Color.White,fontSize=12.sp,lineHeight=17.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(heading,color=Color.White,fontSize=24.sp,lineHeight=29.sp,letterSpacing=(-.4).sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(description,color=Color(0xFFE3EDFF),fontSize=14.sp,lineHeight=20.sp)
        }
    }
}

@Composable fun StatusLine(u:Ui){
    AnimatedVisibility(u.busy){
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
            Text(when(u.status){Status.CONNECTING->"Connecting to ECAP…";Status.AUTHENTICATING->"Checking your identity…";else->"Reading ECAP records…"},
                style=type.labelMedium,color=palette.onSurfaceVariant)
        }
    }
    if(u.message.isNotBlank()) Surface(color=palette.errorContainer,shape=control){
        Row(Modifier.padding(14.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Icon(Icons.Outlined.ErrorOutline,null,Modifier.size(21.dp))
            Text(u.message,style=type.bodyMedium)
        }
    }
}

@Composable fun Stamp(r:Record,fresh:Boolean){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Icon(if(fresh) Icons.Outlined.CheckCircle else Icons.Outlined.History,null,Modifier.size(15.dp),
            tint=if(fresh) palette.tertiary else palette.onSurfaceVariant)
        Text((if(fresh)"Synced" else "Last read")+" • "+DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(Date(r.at)),
            style=type.labelMedium,color=palette.onSurfaceVariant,letterSpacing=0.sp)
    }
}
