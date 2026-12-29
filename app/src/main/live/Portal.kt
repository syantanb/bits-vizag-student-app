package com.example.live

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import android.util.Base64
import androidx.lifecycle.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject

class Vault(context:Context) {
    private val prefs=context.getSharedPreferences("ecap",Context.MODE_PRIVATE)
    private val key by lazy {
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        store.getKey("ecap",null) ?: KeyGenerator.getInstance(KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("ecap",PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun cipher()=Cipher.getInstance("AES/GCM/NoPadding")
    fun put(id:String,data:JSONObject){
        val c=cipher()
        c.init(Cipher.ENCRYPT_MODE,key)
        c.updateAAD(id.toByteArray())
        prefs.edit().putString(id,Base64.encodeToString(c.iv+c.doFinal(data.toString().toByteArray()),Base64.NO_WRAP)).apply()
    }
    fun get(id:String):JSONObject?=runCatching {
        val bytes=Base64.decode(prefs.getString(id,null) ?: return null,Base64.NO_WRAP)
        val c=cipher()
        c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes,0,12))
        c.updateAAD(id.toByteArray())
        JSONObject(String(c.doFinal(bytes.copyOfRange(12,bytes.size))))
    }.getOrNull()
    fun clear(){ prefs.edit().clear().apply() }
    fun remove(id:String){ prefs.edit().remove(id).apply() }
}

data class Ui(val roll:String="",val live:Boolean=false,val page:Module=Module.HOME,
    val status:Status=Status.NOT_REQUESTED,val message:String="",val start:String="",
    val records:Map<Module,Record> = emptyMap(),val fresh:Set<Module> = emptySet(),
    val notice:String="",val filter:AttendanceFilter=AttendanceFilter(),val portal:Boolean=false,val menu:List<String> = emptyList(),
    val guardOpen:Boolean=false,val guardFocus:String="",val guardStatus:String="",
    val modules:Set<Module> = emptySet(),val remembered:Boolean=false) {
    val busy get()=status in listOf(Status.AUTHENTICATING,Status.CONNECTING,Status.LOADING)
    val signedIn get()=records.containsKey(Module.PROFILE)
}
class StudentPortalRepository(val connector:PortalConnectorManager,val vault:Vault,private val context:Context) {
    suspend fun login(id:String,password:String,remember:Boolean,onSubmit:()->Unit):Ui {
        val profile=connector.signIn(id,password,onSubmit)
        val data=connector.related+(Module.PROFILE to profile)
        val saved=remember && runCatching {
            vault.put("login",JSONObject().put("id",id).put("secret",password))
        }.isSuccess
        if(!saved) vault.remove("login")
        val menu=connector.menu
        return Ui(id,true,notice=if(remember && !saved)"Signed in. Android could not save this login." else "",status=Status.VERIFIED_REAL_DATA,records=data,fresh=connector.related.keys+Module.PROFILE,
            modules=connector.available,menu=menu,remembered=saved,
            start=profile.rows.firstOrNull{it.first().equals("semester start date",true)}?.last().orEmpty())
    }
    suspend fun load(u:Ui,m:Module,forceRecheck:Boolean=false):Ui {
        val settings=GuardSettings(context)
        val guard=m==Module.ATTENDANCE && u.filter.mode==AttendanceMode.Period && settings.enabled(u.roll)
        val repository=AttendanceGuardRepository.get(context)
        val semester=u.records[Module.PROFILE]?.rows?.firstOrNull { it.first().equals("Semester",true) }?.last().orEmpty()
        val now=today()
        val previousEntries=if(guard) runCatching { repository.entries(u.roll) }.getOrElse {
            if(it is CancellationException) throw it
            null
        } else null
        val candidate=previousEntries?.lastOrNull {
            it.snapshot.semester==semester && it.snapshot.range.from==u.start &&
                it.snapshot.range.exclude==u.filter.exclude && (forceRecheck || it.snapshot.day!=now)
        }
        val alreadyChecked=previousEntries.orEmpty().any {
            it.snapshot.day==now && it.previousId==candidate?.id && it.recheck!=null
        }
        var historical: GuardSnapshot?=null
        if(guard && settings.historical && (!alreadyChecked || forceRecheck) && candidate!=null &&
            u.filter.mode==AttendanceMode.Period && validDate(candidate.snapshot.range.to,now)){
            historical=try {
                withTimeoutOrNull(30_000) {
                    connector.fetch(m,u.roll,candidate.snapshot.range.from,u.filter,candidate.snapshot.range.to)
                        .guardSnapshot(semester)
                }
            } catch(e:Problem) {
                if(e.status==Status.SESSION_EXPIRED) throw e
                null
            }
        }
        // Always run the user's actual filter last, so a recheck never replaces the displayed report.
        val r=connector.fetch(m,u.roll,u.start,u.filter)
        var guardStatus=u.guardStatus
        if(guard){
            val snapshot=r.guardSnapshot(semester)
            guardStatus=when {
                previousEntries==null -> "Attendance vault could not be verified. Existing evidence was preserved."
                snapshot==null -> "History captures verified Period reports with an explicit date range."
                else -> try {
                    val sameDay=previousEntries.lastOrNull {
                        it.snapshot.day==snapshot.day && AttendanceComparisonEngine.compatible(it.snapshot,snapshot)
                    }
                    val baseline=if(historical!=null || !alreadyChecked) candidate
                        ?: sameDay ?: previousEntries.lastOrNull { it.snapshot.range.exclude==snapshot.range.exclude }
                        else sameDay ?: candidate
                    val entry=repository.append(u.roll,snapshot,baseline,historical)
                    settings.lastSync=r.at
                    if(entry!=null && baseline!=null){
                        val changes=AttendanceComparisonEngine.compare(baseline.snapshot,snapshot,historical)
                        val exact=changes.any { it.alert && it.verification==GuardVerification.EXACT_RANGE }
                        if(settings.alerts && changes.any { it.alert }) {
                            guardNotification(context,entry.id,if(exact)"Attendance discrepancy detected" else "Attendance needs review",
                                "Open Attendance Guard to review the verified records and comparison.")
                        } else if(settings.thresholds && (baseline.snapshot.count.percent ?: 0.0)>=75 &&
                            (snapshot.count.percent ?: 100.0)<75){
                            guardNotification(context,entry.id,"Attendance threshold crossed","Open Attendance Guard for details.")
                        }
                    }
                    when {
                        historical!=null -> "Previous date range rechecked with ECAP."
                        alreadyChecked -> "Previous date range was rechecked today."
                        candidate!=null -> "Historical range could not be confirmed in this refresh."
                        else -> "Verified Period report saved. A later refresh can compare this baseline."
                    }
                } catch(e:Exception) {
                    if(e is CancellationException) throw e
                    "Attendance vault could not be written. Existing evidence was preserved."
                }
            }
        }
        val extras=if(m==Module.PROFILE) connector.related else emptyMap()
        val records=u.records+extras+(m to r)
        return u.copy(guardStatus=guardStatus,records=records,fresh=u.fresh+extras.keys+m,modules=connector.available,
            start=if(m==Module.CALENDAR) semesterStart(r.rows,today()).orEmpty() else u.start,
            status=if(r.empty) Status.VERIFIED_EMPTY else Status.VERIFIED_REAL_DATA,message="")
    }
}
class StudentPortalViewModel(app:Application):AndroidViewModel(app) {
    val browser=EcapBrowserConnector(app)
    private val vault=Vault(app)
    private val repo=StudentPortalRepository(PortalConnectorManager(browser),vault,app)
    private val state=MutableStateFlow(Ui())
    val ui=state.asStateFlow()
    private var job:Job?=null
    private val prefs=app.getSharedPreferences("preferences",Context.MODE_PRIVATE)
    private val connectivity=app.getSystemService(ConnectivityManager::class.java)
    fun option(key:String)=prefs.getBoolean(key,key=="alerts" || key=="launch")
    fun setOption(key:String,value:Boolean){prefs.edit().putBoolean(key,value).apply()}
    internal val guardSettings=GuardSettings(app)
    private var requestedGuard: String?=null
    fun requestGuard(id: String) {
        if (id.isNotEmpty() && !id.matches(Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))) return
        requestedGuard=id
        if(state.value.signedIn) state.update{it.copy(page=Module.ATTENDANCE,guardOpen=true,guardFocus=id)}
    }
    // Guard evidence requires an exact date range. Never replace a cumulative or monthly card with it.
    private suspend fun capturePeriod(current:Ui, force:Boolean=false):Ui {
        var period=current.copy(filter=current.filter.forGuard())
        if(period.start.isBlank() && Module.CALENDAR in period.modules){
            try { period=repo.load(period,Module.CALENDAR) }
            catch(e:Problem){ if(e.status!=Status.PARSER_ERROR) throw e }
        }
        val saved=repo.load(period,Module.ATTENDANCE,force)
        return if(current.filter.mode==AttendanceMode.Period) saved else current.copy(
            status=current.status,guardStatus=saved.guardStatus,start=saved.start)
    }
    private suspend fun refreshAttendance(){
        val report=repo.load(state.value,Module.ATTENDANCE)
        if(report.filter.mode==AttendanceMode.Period || !guardSettings.enabled(report.roll)){
            state.value=report
            return
        }
        state.value=report.copy(status=Status.LOADING)
        state.value=try {
            withTimeoutOrNull(45_000){capturePeriod(report)}
                ?: report.copy(guardStatus="Period report timed out. Retry in Attendance Guard.")
        } catch(e:Problem){
            if(e.status==Status.SESSION_EXPIRED || e.status==Status.NETWORK_ERROR) throw e
            report.copy(guardStatus="Period report unavailable. Check the semester date in Attendance.")
        }
    }
    fun recheckGuard(){
        if(!state.value.live || !guardSettings.enabled(state.value.roll)) return
        runTask(Status.LOADING){
            val current=state.value
            state.value=capturePeriod(current,true).copy(status=Status.VERIFIED_REAL_DATA)
        }
    }
    fun showGuard(show:Boolean){
        state.update{it.copy(guardOpen=show,guardFocus=if(show)it.guardFocus else "")}
    }
    private var nextAttempt=0L
    private var backoff=60000L
    fun autoRefresh(){
        val u=state.value
        val guard=guardSettings.enabled(u.roll) && guardSettings.hours>0
        if(!u.live || u.busy || u.portal || (!guard && !option("auto")) || u.page !in listOf(Module.HOME,Module.ATTENDANCE)) return
        val network=connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return
        if((option("wifi") || (guard && guardSettings.wifi)) && !network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return
        val now=System.currentTimeMillis()
        val interval=if(guard) guardSettings.hours * 3_600_000L else 1_800_000L
        if(now<nextAttempt || now-(u.records[Module.ATTENDANCE]?.at ?: 0L)<interval) return
        nextAttempt=now+backoff
        backoff=minOf(1800000L,backoff*2)
        if(guard){
            runTask(Status.LOADING){
                state.update{it.copy(fresh=it.fresh-Module.ATTENDANCE)}
                refreshAttendance()
                backoff=60_000L
            }
        }else refreshAll()
    }
    fun refreshAll(){
        if(!state.value.live) return
        runTask(Status.LOADING){
            val targets=listOf(Module.PROFILE,Module.ATTENDANCE,Module.CALENDAR)+
                state.value.records.keys.filter{it !in listOf(Module.MARKS,Module.HISTORY,Module.BACKLOGS)}
            for(m in targets.distinct().filter{it in state.value.modules}){
                state.update{it.copy(status=Status.LOADING,fresh=it.fresh-m)}
                state.value=repo.load(state.value,m).copy(status=Status.LOADING)
                delay(550)
            }
            backoff=60000L
            state.update{it.copy(status=Status.VERIFIED_REAL_DATA)}
        }
    }
    fun logout(){
        job?.cancel()
        vault.clear()
        scheduleGuard(getApplication(),false)
        requestedGuard=null
        prefs.edit().clear().apply()
        state.value=Ui(status=Status.LOADING)
        job=viewModelScope.launch{
            try {
                withTimeoutOrNull(3500){
                    val sent=browser.call("open",JSONObject().put("names",org.json.JSONArray(listOf("logout","signout"))))
                    if(sent.optBoolean("sent")) repeat(6){
                        delay(400)
                        if(browser.call().optBoolean("login")) return@withTimeoutOrNull
                    }
                }
            } catch(_:Exception){
                // Local session removal must also work when ECAP is down.
            } finally { browser.dispose(); state.value=Ui() }
        }
    }
    init {
        vault.remove("records")
        viewModelScope.launch {
            vault.get("login")?.let{ state.value=Ui(roll=it.getString("id"),remembered=true) }
        }
    }
    fun saved()=vault.get("login")
    fun forgetUnavailableLogin(){
        vault.remove("login")
        state.update{it.copy(remembered=false,message="The saved login is unavailable. Enter your password again.")}
    }
    private fun connected()=connectivity.activeNetwork!=null
    private val watcher=object:ConnectivityManager.NetworkCallback(){
        override fun onLost(network:android.net.Network){
            viewModelScope.launch {
                if(!connected() && state.value.live){
                    job?.cancel()
                    browser.clear()
                    state.update { it.copy(live=false,records=it.records.filterKeys { key -> key==Module.PROFILE },
                        fresh=emptySet(),portal=false,status=Status.NETWORK_ERROR,
                        message="Connection lost. Saved Attendance Guard history is available.") }
                }
            }
        }
    }
    init {
        connectivity.registerDefaultNetworkCallback(watcher)
        viewModelScope.launch {
            browser.rendererLost.collect { lost ->
                if (lost) {
                    job?.cancel()
                    state.update { it.copy(live=false,portal=false,fresh=emptySet(),
                        records=it.records.filterKeys { module -> module==Module.PROFILE },
                        status=Status.SESSION_EXPIRED,message="Android closed the portal session. Sign in again.") }
                }
            }
        }
    }
    fun portal(title:String?=null)=runTask(Status.LOADING){
        val menu=browser.call("menu")
        if(menu.optBoolean("login")) fail("Session expired. Sign in again.",Status.SESSION_EXPIRED)
        if(title!=null && !browser.call("item",JSONObject().put("title",title)).optBoolean("sent"))
            fail("This menu entry is no longer available.",Status.MODULE_UNAVAILABLE)
        state.update{it.copy(portal=true,status=Status.NOT_REQUESTED)}
    }
    fun closePortal(){
        state.update{it.copy(portal=false)}
        open(Module.HOME)
    }
    fun filter(value:AttendanceFilter,apply:Boolean=true){
        if(state.value.busy) return
        state.update{it.copy(filter=value,records=it.records-Module.ATTENDANCE,fresh=it.fresh-Module.ATTENDANCE,message="")}
        if(apply) open(Module.ATTENDANCE)
    }
    private fun runTask(status:Status,block:suspend ()->Unit){
        if(job?.isActive==true) return
        state.update{it.copy(status=status,message="")}
        job=viewModelScope.launch {
            try{
                if(!connected()) fail("Internet required to read ECAP.",Status.NETWORK_ERROR)
                withTimeout(90000){block()}
            } catch(e:Exception){
                if(e is CancellationException && e !is TimeoutCancellationException) throw e
                val problem=e as? Problem
                val expired=problem?.status==Status.SESSION_EXPIRED || !connected()
                if(problem?.status==Status.SESSION_EXPIRED && state.value.live &&
                    guardSettings.enabled(state.value.roll) && guardSettings.reminders) {
                    guardNotification(getApplication(),"","Attendance session expired","Open the app and sign in to check attendance.")
                }
                if(expired || !state.value.live) browser.clear()
                if(expired) state.value=Ui(roll=state.value.roll,remembered=state.value.remembered)
                state.update { it.copy(status=problem?.status ?: Status.PARSER_ERROR,
                    message=problem?.message ?: when(e){
                        is TimeoutCancellationException->browser.stage+" timed out. Please retry."
                        is org.json.JSONException->browser.stage+" returned incomplete data. Please retry."
                        else->browser.stage+" failed ("+e.javaClass.simpleName+"). Please retry."
                    },
                    live=it.live && !expired,fresh=if(expired) emptySet() else it.fresh) }
            }
        }
    }
    fun login(id:String,secret:String,remember:Boolean)=runTask(Status.CONNECTING){
        if(secret.length>512 || id.length>64) fail("Check the length of your sign-in details.")
        if(secret.isBlank() || id.isBlank()) fail("Enter your roll number and password.")
        state.value=repo.login(id.trim().uppercase(java.util.Locale.ROOT),secret,remember){
            state.update{it.copy(status=Status.AUTHENTICATING)}
        }
        requestedGuard?.let { id ->
            state.update { it.copy(page=Module.ATTENDANCE,guardOpen=true,guardFocus=id) }
            requestedGuard=null
        }
        if(guardSettings.enabled(state.value.roll)) scheduleGuard(getApplication(),true)
        if(option("launch") && Module.ATTENDANCE in state.value.modules){
            state.update{it.copy(status=Status.LOADING)}
            refreshAttendance()
        }
    }
    fun startDate(s:String){state.update{it.copy(start=s,records=it.records-Module.ATTENDANCE,fresh=it.fresh-Module.ATTENDANCE)}}
    fun open(m:Module){
        if(state.value.busy) return
        if(!state.value.live){
            if(state.value.signedIn && m==Module.ATTENDANCE) state.update{it.copy(page=m,guardOpen=true)}
            return
        }
        state.update { it.copy(page=m,filter=it.filter.entering(it.page,m),message="",status=Status.NOT_REQUESTED,guardOpen=if(m==Module.ATTENDANCE)it.guardOpen else false) }
        if(m==Module.MORE || m==Module.SETTINGS) return
        if(m==Module.ACADEMICS){
            if(Module.CALENDAR in state.value.modules) runTask(Status.LOADING){
                state.update{it.copy(fresh=it.fresh-Module.CALENDAR)}
                state.value=repo.load(state.value,Module.CALENDAR)
            }
            return
        }
        if(m==Module.HOME){
            runTask(Status.LOADING){
                state.update{it.copy(fresh=emptySet())}
                state.value=repo.load(state.value,Module.PROFILE).copy(status=Status.LOADING)
                if(Module.ATTENDANCE in state.value.modules)
                    state.value=repo.load(state.value,Module.ATTENDANCE)
                else state.update{it.copy(status=Status.VERIFIED_REAL_DATA)}
            }
            return
        }
        runTask(Status.LOADING){
            state.update{it.copy(fresh=it.fresh-m)}
            if(m==Module.ATTENDANCE && state.value.filter.mode==AttendanceMode.Period && state.value.start.isBlank() && Module.CALENDAR in state.value.modules && Module.CALENDAR !in state.value.fresh){
                try { state.value=repo.load(state.value,Module.CALENDAR).copy(status=Status.LOADING) }
                catch(e:Problem){if(e.status!=Status.PARSER_ERROR) throw e}
            }
            if(m==Module.ATTENDANCE && state.value.guardOpen) refreshAttendance()
            else state.value=repo.load(state.value,m)
        }
    }
    fun clearCache(){
        vault.remove("records")
        state.update{it.copy(records=it.records.filterKeys{m->m==Module.PROFILE},fresh=it.fresh.intersect(setOf(Module.PROFILE)))}
    }
    fun exit(logout:Boolean){
        job?.cancel()
        browser.clear()
        if(logout) { browser.dispose(); vault.clear(); scheduleGuard(getApplication(),false) }
        state.value=if(logout) Ui() else Ui(roll=state.value.roll,remembered=state.value.remembered)
    }
    override fun onCleared(){connectivity.unregisterNetworkCallback(watcher);browser.dispose()}
}

private fun Record.guardSnapshot(semester:String):GuardSnapshot? {
    val dateRange=period ?: return null
    if(source.isBlank() || semester.isBlank() || empty || subjects(rows)==null) return null
    return GuardSnapshot(semester,dateRange,at,rows,source)
}
