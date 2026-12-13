package com.example.live

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable private fun ProgressRing(c:Count){
    val target=c.percent
    var draw by remember(c){mutableStateOf(false)}
    LaunchedEffect(c){ draw=true }
    val progress by animateFloatAsState(if(draw) (target?.toFloat() ?: 0f)/100f else 0f,
        tween(850,easing=FastOutSlowInEasing),label="Attendance progress")
    Box(Modifier.size((116*androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f,1.8f)).dp),contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxSize().padding(6.dp)){
            val stroke=Stroke(9.dp.toPx(),cap=StrokeCap.Round)
            drawCircle(Color.White.copy(.16f),style=stroke)
            if(progress>0) drawArc(Gold,-90f,360f*progress,false,style=stroke)
        }
        Text(if(target==null)"—" else "%.2f%%".format(target),fontSize=20.sp,
            fontWeight=FontWeight.Bold,letterSpacing=(-.5).sp,color=Color.White)
    }
}

@Composable fun AttendanceCard(r:Record,open:(()->Unit)?=null){
    val list=subjects(r.rows) ?: return
    val c=list.overall()
    val caption=r.range.split(" • ")
    Column(Modifier.fillMaxWidth().clip(rounded)
        .background(Brush.linearGradient(listOf(Color(0xFF092A55),Color(0xFF124C9D))))
        .then(if(open!=null) Modifier.clickable(onClick=open) else Modifier).padding(18.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)){
        AdaptiveColumns(132, first={ProgressRing(c)}, second={
            Text("Attendance",color=Color.White,style=type.titleLarge,fontWeight=FontWeight.Bold)
            Text(caption.first(),color=Color.White,style=type.bodyMedium)
            Text(caption.drop(1).joinToString(" • "),color=Color(0xFFD8E7FF),style=type.bodySmall)
            if(open!=null) Row(verticalAlignment=Alignment.CenterVertically){
                Text("View details",color=Gold,style=type.labelLarge,modifier=Modifier.weight(1f,false))
                Icon(Icons.Outlined.ChevronRight,null,tint=Gold,modifier=Modifier.size(18.dp))
            }
        })
        HorizontalDivider(color=Color.White.copy(.2f))
        Row(Modifier.fillMaxWidth()){
            listOf("Attended" to c.attended,"Held" to c.total,"Absent" to c.total-c.attended).forEachIndexed{i,(label,n)->
                if(i!=0) Box(Modifier.height(44.dp).width(1.dp).background(Color.White.copy(.2f)))
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(n.toString(),fontWeight=FontWeight.Bold,fontSize=21.sp,color=Color.White)
                    Text(label,style=type.labelMedium,color=Color(0xFFD0E3FF))
                }
            }
        }
    }
}

@Composable fun Meter(c:Count){
    val pct=c.percent
    val tint=when{
        pct==null->palette.onSurfaceVariant
        pct<75->palette.error
        pct<85->palette.primary
        else->palette.tertiary
    }
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(if(pct==null)"No classes held" else c.attended.toString()+" of "+c.total+" attended",
            Modifier.weight(1f),style=type.bodyMedium,color=palette.onSurfaceVariant)
        if(pct!=null) Text("%.2f%%".format(pct),color=tint,fontWeight=FontWeight.Bold)
    }
    if(pct!=null) LinearProgressIndicator({(pct/100).toFloat()},Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
        color=tint,trackColor=palette.surfaceContainerHigh)
}

@Composable fun AttendanceFilters(vm:StudentPortalViewModel,u:Ui){
    val f=u.filter
    Panel {
        Segments(AttendanceMode.entries.map{it.title},f.mode.ordinal,!u.busy){
            if(it!=f.mode.ordinal) vm.filter(f.copy(mode=AttendanceMode.entries[it]))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Exclude other subjects",Modifier.weight(1f),style=type.titleMedium)
            Switch(f.exclude,{vm.filter(f.copy(exclude=it))},enabled=!u.busy)
        }
        if(f.mode==AttendanceMode.Monthly) OutlinedTextField(f.month,{vm.filter(f.copy(month=it),false)},
            Modifier.fillMaxWidth(),label={Text("Month • MM/YYYY")},enabled=!u.busy,singleLine=true,shape=control,
            leadingIcon={Icon(Icons.Outlined.CalendarMonth,null)})
        if(f.mode==AttendanceMode.Period){
            OutlinedTextField(u.start,vm::startDate,Modifier.fillMaxWidth(),enabled=!u.busy,singleLine=true,
                shape=control,leadingIcon={Icon(Icons.Outlined.DateRange,null)},label={Text("Semester start • DD/MM/YYYY")})
            val fromCalendar=Module.CALENDAR in u.fresh && semesterStart(u.records.getValue(Module.CALENDAR).rows,today())==u.start
            Text((if(fromCalendar)"ECAP calendar • " else "")+"Through "+today()+" IST",
                style=type.bodySmall,color=palette.onSurfaceVariant)
        }
        PrimaryAction("Refresh attendance",Icons.Outlined.Refresh,!u.busy){vm.open(Module.ATTENDANCE)}
    }
}

@Composable fun Attendance(r:Record,alerts:Boolean){
    val list=subjects(r.rows) ?: return
    val c=list.overall()
    var selected by remember { mutableIntStateOf(0) }
    val goals=listOf(75,80,85,90)
    AttendanceCard(r)
    if(c.total>0) Panel {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Icon(Icons.Outlined.TrackChanges,null,tint=palette.primary)
            Text("Attendance goal",style=type.titleLarge)
        }
        if(alerts && c.percent!!<75) Text("Below 75%",color=palette.error,fontWeight=FontWeight.SemiBold)
        Segments(goals.map{"$it%"},selected){selected=it}
        AnimatedContent(selected,label="Goal calculation"){index->
            val goal=goals[index]
            val n=c.needed(goal)
            Text(if(n>0)"Attend the next $n classes to reach $goal%."
                else "You can miss "+c.misses(goal)+" classes and stay at or above $goal%.",style=type.bodyLarge)
        }
        Text("Calculated from the selected ECAP report.",style=type.bodySmall,color=palette.onSurfaceVariant)
    }
    SubjectReport(list,goals[selected])
}
