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
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.StudentPortalTheme
import kotlinx.coroutines.*

class MainActivity:ComponentActivity(){
    private val vm by viewModels<StudentPortalViewModel>()
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent.getStringExtra(GUARD_INTENT)?.let(vm::requestGuard)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED){
                while(isActive){vm.autoRefresh();delay(60000)}
            }
        }
        setContent {
            val u by vm.ui.collectAsStateWithLifecycle()
            val challenge by vm.browser.challenge.collectAsStateWithLifecycle()
            LaunchedEffect(u.signedIn,u.busy,challenge){
                if(u.signedIn || u.busy || challenge || u.remembered) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            val prefs=remember{getSharedPreferences("appearance",MODE_PRIVATE)}
            var theme by remember { mutableIntStateOf(prefs.getInt("theme",1).coerceIn(0,2)) }
            val choose:(Int)->Unit={theme=it;prefs.edit().putInt("theme",it).apply()}
            val dark=if(theme==0) isSystemInDarkTheme() else theme==2
            SideEffect {
                WindowCompat.getInsetsController(window,window.decorView).apply {
                    isAppearanceLightStatusBars=!dark
                    isAppearanceLightNavigationBars=!dark
                }
            }
            StudentPortalTheme(dark){
                Surface(Modifier.fillMaxSize()){
                    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(palette.surfaceVariant,palette.background)))){
                        val layout=portalLayout(maxWidth.value,maxHeight.value,LocalDensity.current.fontScale)
                        val holder by vm.browser.attached.collectAsStateWithLifecycle()
                        holder?.let { web ->
                            key(web){
                                Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()){
                                    if(u.portal) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                        TextButton(vm::closePortal){Text("Back to app")}
                                        Spacer(Modifier.weight(1f))
                                        TextButton(vm::logout){Text("Log out")}
                                    }
                                    AndroidView({web},if(challenge || u.portal) Modifier.fillMaxSize() else Modifier.size(1.dp))
                                }
                            }
                        }
                        if(!challenge && !u.portal) Scaffold(
                            contentWindowInsets=WindowInsets.safeDrawing,
                            containerColor=Color.Transparent,
                            topBar={Masthead(u,theme,choose)},
                            bottomBar={
                                if(u.signedIn && !layout.rail) PortalNavigation(vm,u,layout,false)
                            }
                        ){pad->
                            Row(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()){
                                if(u.signedIn && layout.rail) PortalNavigation(vm,u,layout,true)
                                key(u.page,u.signedIn){
                                    Box(Modifier.weight(1f).fillMaxHeight(),contentAlignment=Alignment.TopCenter){
                                        Appear{
                                            Column(Modifier.widthIn(max=if(u.signedIn && layout.expanded)920.dp else 620.dp)
                                                .fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                                                verticalArrangement=Arrangement.spacedBy(14.dp),
                                                horizontalAlignment=Alignment.CenterHorizontally){
                                                if(!u.signedIn) Login(vm,u) else Dashboard(vm,u,theme,choose)
                                                Spacer(Modifier.height(6.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            BackHandler(u.signedIn && (u.portal || u.page!=Module.HOME)){
                if(u.portal) vm.closePortal() else vm.open(if(u.page.ordinal>4) Module.MORE else Module.HOME)
            }
        }
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(GUARD_INTENT)?.let(vm::requestGuard)
    }
    override fun onResume(){super.onResume();vm.browser.resume()}
    override fun onPause(){vm.browser.pause();super.onPause()}
}

@Composable private fun PortalNavigation(vm:StudentPortalViewModel,u:Ui,layout:PortalLayout,rail:Boolean){
    val modules=Module.entries.take(5)
    fun selected(i:Int,m:Module)=u.page==m || (i==4 && u.page.ordinal>4)
    if(rail){
        Surface(color=palette.surface) {
            Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal=6.dp,vertical=8.dp)){
                modules.forEachIndexed { i,m ->
                    NavigationRailItem(selected(i,m),{vm.open(m)},{Icon(m.symbol(),m.title)},enabled=!u.busy,
                        modifier=Modifier.widthIn(min=64.dp).semantics { contentDescription=m.title })
                }
            }
        }
    } else NavigationBar(containerColor=palette.surface,tonalElevation=0.dp){
        modules.forEachIndexed { i,m ->
            NavigationBarItem(selected(i,m),{vm.open(m)},{Icon(m.symbol(),if(layout.compactLabels)m.title else null)},
                enabled=!u.busy,
                colors=NavigationBarItemDefaults.colors(indicatorColor=palette.primaryContainer,
                    selectedIconColor=palette.primary,selectedTextColor=palette.primary),
                label=if(layout.compactLabels)null else {{ Text(m.title,style=type.labelMedium,maxLines=1) }})
        }
    }
}

@Composable fun Login(vm:StudentPortalViewModel,u:Ui){
    var id by remember(u.roll){mutableStateOf(u.roll)}
    var secret by remember{mutableStateOf("")}
    var show by remember{mutableStateOf(false)}
    val window=(androidx.compose.ui.platform.LocalContext.current as ComponentActivity).window
    LaunchedEffect(secret.isNotEmpty(),id.isNotEmpty(),u.busy){
        if(secret.isNotEmpty() || id.isNotEmpty() || u.busy) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    var rememberLogin by remember(u.remembered){mutableStateOf(u.remembered)}
    val saved=u.remembered && id==u.roll && secret.isEmpty()
    var acceptsHttp by remember { mutableStateOf(false) }
    val ready=acceptsHttp && id.isNotBlank() && (secret.isNotEmpty() || saved)
    val focus=LocalFocusManager.current
    var attempted by remember{mutableStateOf(false)}
    val submit:()->Unit={
        attempted=true
        if(ready && !u.busy){
            focus.clearFocus()
            val pass=if(saved) vm.saved()?.getString("secret").orEmpty() else secret
            attempted=false
            if(saved && pass.isBlank()) vm.forgetUnavailableLogin() else vm.login(id,pass,rememberLogin)
            show=false
            secret=""
        }
    }
    CampusBanner("BITS Vizag","Baba Institute of Technology and Sciences","VISAKHAPATNAM")
    Panel {
        Text("Sign in to ECAP",style=type.headlineLarge,fontWeight=FontWeight.Bold)
        Text("Independent student app • Sign in with your own ECAP account.",style=type.bodyMedium,color=palette.onSurfaceVariant)
        OutlinedTextField(id,{id=it.trim().uppercase(java.util.Locale.ROOT)},Modifier.fillMaxWidth(),enabled=!u.busy,label={Text("Roll number")},singleLine=true,isError=attempted && id.isBlank(),
            shape=control,keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Characters,imeAction=ImeAction.Next),
            keyboardActions=KeyboardActions(onNext={focus.moveFocus(FocusDirection.Down)}),leadingIcon={Icon(Icons.Outlined.Badge,null)})
        OutlinedTextField(secret,{secret=it},Modifier.fillMaxWidth(),enabled=!u.busy,label={Text(if(saved)"Saved password" else "Password")},singleLine=true,
            isError=attempted && secret.isEmpty() && !saved,shape=control,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password,imeAction=ImeAction.Done),
            keyboardActions=KeyboardActions(onDone={submit()}),
            visualTransformation=if(show) VisualTransformation.None else PasswordVisualTransformation(),
            leadingIcon={Icon(Icons.Outlined.Lock,null)},trailingIcon={IconButton({show=!show}){
                Icon(if(show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,if(show)"Hide password" else "Show password")
            }})
        Row(Modifier.fillMaxWidth().clip(control).clickable(enabled=!u.busy){rememberLogin=!rememberLogin},
            verticalAlignment=Alignment.CenterVertically){
            Checkbox(rememberLogin,null,Modifier.padding(end=10.dp).heightIn(min=48.dp),enabled=!u.busy)
            Text("Remember login on this device",style=type.bodyMedium)
        }
        AnimatedVisibility(rememberLogin){
            Text("Saves encrypted credentials on this device. An internet connection is required.",style=type.bodySmall,color=palette.onSurfaceVariant)
        }
        Surface(color=if(palette.surface.luminance()>.5) Color(0xFFFFF6DF) else Color(0xFF402F13),
            contentColor=if(palette.surface.luminance()>.5) Color(0xFF634100) else Color(0xFFFFDE9C),shape=control){
            Row(Modifier.padding(13.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Icon(Icons.Outlined.WarningAmber,null,Modifier.size(21.dp))
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Text("ECAP uses unencrypted HTTP",style=type.labelLarge,letterSpacing=0.sp)
                    Text("Others on the network could read your password or alter records. Even a trusted network cannot guarantee privacy. Ask the college for HTTPS.",style=type.bodySmall,letterSpacing=0.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().clip(control).clickable(enabled=!u.busy){acceptsHttp=!acceptsHttp},
            verticalAlignment=Alignment.CenterVertically){
            Checkbox(acceptsHttp,null,Modifier.padding(end=10.dp).heightIn(min=48.dp),enabled=!u.busy)
            Text("I understand the risk of signing in over HTTP.",style=type.bodyMedium)
        }
        if(attempted && !ready) Text(if(!acceptsHttp) "Review the HTTP warning before signing in." else "Enter your roll number and password to continue.",color=palette.error,style=type.bodyMedium)
        if(u.busy || u.message.isNotBlank()) StatusLine(u)
        PrimaryAction(if(u.message.isBlank()) "Sign in to ECAP" else "Retry sign in",Icons.AutoMirrored.Outlined.ArrowForward,!u.busy,submit)
        if(u.busy) TextButton({vm.exit(false)}){Text("Cancel")}
        if(u.remembered && !u.busy) TextButton({vm.exit(true)}){Text("Forget this account")}
    }
    Text("Independent student app • Not college endorsed",style=type.bodySmall,letterSpacing=0.sp,color=palette.onSurfaceVariant)
}

@Composable fun Dashboard(vm:StudentPortalViewModel,u:Ui,theme:Int,setTheme:(Int)->Unit){
    val m=u.page
    var interactive by remember { mutableStateOf<String?>(null) }
    interactive?.let{item->
        AlertDialog(onDismissRequest={interactive=null},title={Text("Open live ECAP")},text={
            Text("You’ll use the college’s own controls over HTTP. Review any form before submitting. Changes you submit go directly to ECAP.")
        },confirmButton={TextButton({interactive=null;vm.portal(item.ifBlank{null})}){Text("Open ECAP")}},
            dismissButton={TextButton({interactive=null}){Text("Cancel")}})
    }
    if(m!=Module.HOME) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        if(m.ordinal>4) IconButton({vm.open(Module.MORE)},enabled=!u.busy){Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back to More")}
        Text(m.title,Modifier.weight(1f),style=type.headlineLarge,fontWeight=FontWeight.Bold)
        if(m==Module.MORE) IconButton({vm.open(Module.SETTINGS)},enabled=!u.busy){Icon(Icons.Outlined.Settings,"Settings")}
    }
    if(u.busy || u.message.isNotBlank()) StatusLine(u)
    if(u.notice.isNotEmpty()) Text(u.notice,style=type.bodySmall)
    if(!u.live) Button({vm.exit(false)}){Text("Reconnect")}
    when(m){
        Module.HOME->{
            if(!u.busy && u.message.isNotEmpty()) PrimaryAction("Retry dashboard",Icons.Outlined.Refresh){vm.open(Module.HOME)}
            Home(vm,u)
        }
        Module.MORE->More(vm,u){interactive=it}
        Module.SETTINGS->{
            AboutStudentApp()
            Panel {
                Text("Appearance",style=type.titleLarge)
                Segments(listOf("System","Light","Dark"),theme,choose=setTheme)
            }
            SectionTitle("Synchronization")
            Panel {
            if(u.live) PrimaryAction("Refresh synced modules",Icons.Outlined.Sync,!u.busy,vm::refreshAll)
            for((key,label) in listOf("launch" to "Refresh attendance after sign-in",
                "auto" to "Sync on Home every 30 minutes","wifi" to "Automatic sync on Wi-Fi only","alerts" to "Low attendance warnings")){
                var checked by remember(key){mutableStateOf(vm.option(key))}
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(label,Modifier.weight(1f))
                    Switch(checked,{checked=it;vm.setOption(key,it)})
                }
            }
            }
            SectionTitle("Session")
            Panel {
                Text(u.modules.joinToString{it.title}.ifEmpty{"No modules discovered"},color=palette.onSurfaceVariant,style=type.bodyMedium)
                u.records.forEach{(k,v)->Text(k.title,fontWeight=FontWeight.SemiBold);Stamp(v,k in u.fresh)}
                TextButton({interactive=""},enabled=!u.busy){Text("Open original portal (HTTP)")}
                TextButton({vm.exit(false)},enabled=!u.busy){Text("Reconnect portal")}
                TextButton(vm::clearCache,enabled=!u.busy){Text("Clear current records")}
                OutlinedButton(vm::logout,Modifier.fillMaxWidth().heightIn(min=50.dp),shape=control,enabled=!u.busy,
                    colors=ButtonDefaults.outlinedButtonColors(contentColor=palette.error)){Text("Log out and clear session")}
            }
        }
        Module.ACADEMICS->{
            val academic=listOf(Module.MARKS,Module.HISTORY,Module.ASSIGNMENTS,Module.BACKLOGS,Module.REGISTER)
            academic.filter{it in u.modules}.forEach{item->
                ListAction(item.title,item.symbol(),enabled=!u.busy){vm.open(item)}
            }
            SectionTitle("Academic calendar")
            val calendar=u.records[Module.CALENDAR]?.takeIf{Module.CALENDAR in u.fresh}
            if(calendar!=null){
                Stamp(calendar,true)
                ReportTable(listOf("Event","From","Through"),
                    calendar.rows.drop(1).filter { it.size>=4 }.map { listOf(it[3],it[1],it[2]) })
            }
            if(Module.CALENDAR in u.modules) PrimaryAction("Refresh calendar",Icons.Outlined.Refresh,!u.busy){vm.open(Module.ACADEMICS)}
        }
        else->{
            if(m==Module.ATTENDANCE){
                TextButton({vm.showGuard(!u.guardOpen)}) { Text(if(u.guardOpen)"Back to attendance report" else "Attendance Guard") }
                if(u.guardOpen){
                    AttendanceGuardScreen(vm,u)
                    return
                }
            }
            if(m==Module.ATTENDANCE) AttendanceFilters(vm,u)
            else if(u.live) PrimaryAction("Refresh "+m.title.lowercase(),Icons.Outlined.Refresh,!u.busy){vm.open(m)}
            if(!u.busy) u.menu.firstOrNull{it.lowercase().replace(Regex("[^a-z0-9]"),"") in m.keys}?.let{title->
                TextButton({interactive=title}){Text("View original ECAP page")}
            }
            val record=u.records[m]?.takeIf{m in u.fresh}
            if(record==null && !u.busy && u.message.isEmpty()) Text("Refresh to request this report from ECAP.")
            if(record!=null){
                Stamp(record,m in u.fresh)
                if(m==Module.TIMETABLE && record.range.isNotEmpty()) Panel {Text(record.range)}
                if(record.empty) Text(when(m){
                    Module.BACKLOGS->"ECAP reports no backlogs."
                    Module.LIBRARY->"ECAP reports no books on loan."
                    Module.ASSIGNMENTS->"ECAP reports no assignments."
                    Module.PENDING->"ECAP reports no pending assignments."
                    else->"ECAP reported no records for this request."
                })
                if(m==Module.ATTENDANCE) Attendance(record,vm.option("alerts"))
                if(m==Module.PROFILE) Profile(record)
                else if(m==Module.HISTORY) record.rows.drop(1).forEach{row->Panel{
                    Text(row.first(),fontWeight=FontWeight.Bold)
                    Meter(Count(row[2].toInt(),row[1].toInt()))
                }}
                else if(m!=Module.ATTENDANCE && !record.empty && record.rows.isNotEmpty()){
                    if(m==Module.MARKS) GradeBreakdown(record.rows)
                    ReportTable(record.rows.first(),record.rows.drop(1))
                }
            }
        }
    }
}
