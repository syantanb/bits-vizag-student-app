package com.example.live

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.*
import java.io.ByteArrayInputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.*
import kotlin.coroutines.resume

const val LOGIN="http://115.245.45.2/ecap/Default.aspx?ReturnUrl=%2fecap%2fprintreport.aspx"
class Problem(val status:Status,override val message:String):Exception(message)
fun fail(message:String,status:Status=Status.PARSER_ERROR):Nothing=throw Problem(status,message)
fun trusted(url:Uri)=url.scheme=="http" && url.encodedAuthority=="115.245.45.2"

@SuppressLint("SetJavaScriptEnabled")
class EcapBrowserConnector(private val context:Context) {
    private val script by lazy { context.assets.open("ecap.js").bufferedReader().use{it.readText()} }
    val challenge=MutableStateFlow(false)
    var stage="Opening ECAP"
        private set
    private var network=false
    private var rejected=false
    private val cookies by lazy { CookieManager.getInstance() }
    val attached=MutableStateFlow<WebView?>(null)
    val rendererLost=MutableStateFlow(false)
    fun resume(){attached.value?.onResume()}
    fun pause(){attached.value?.onPause()}
    private fun createView()=WebView(context).apply {
        WebView.setWebContentsDebuggingEnabled(false)
        settings.apply {
            javaScriptEnabled=true
            allowFileAccess=false
            allowContentAccess=false
            cacheMode=WebSettings.LOAD_NO_CACHE
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort=true
            loadWithOverviewMode=true
            builtInZoomControls=true
            displayZoomControls=false
        }
        cookies.setAcceptThirdPartyCookies(this,false)
        webViewClient=object:WebViewClient(){
            override fun onRenderProcessGone(view:WebView,detail:RenderProcessGoneDetail):Boolean {
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                if(attached.value===view){
                    attached.value=null
                    clear()
                    rendererLost.value=true
                    challenge.value=false
                }
                view.destroy()
                return true
            }
            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=!trusted(request.url)
            override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest):WebResourceResponse? =
                if(trusted(request.url)) null else WebResourceResponse("text/plain","UTF-8",ByteArrayInputStream(byteArrayOf()))
            override fun onReceivedError(view:WebView,request:WebResourceRequest,error:WebResourceError){
                if(request.isForMainFrame) network=true
            }
            override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,error:WebResourceResponse){
                if(request.isForMainFrame) network=true
            }
        }
        webChromeClient=object:WebChromeClient(){
            override fun onConsoleMessage(consoleMessage:ConsoleMessage)=true
            override fun onJsAlert(view:WebView,url:String,message:String,result:JsResult):Boolean {
                rejected=Regex("invalid|incorrect|wrong password",RegexOption.IGNORE_CASE).containsMatchIn(message)
                result.confirm()
                return true
            }
            override fun onJsConfirm(view:WebView,url:String,message:String,result:JsResult):Boolean {
                result.cancel()
                return true
            }
        }
    }
    fun clear(){
        val view=attached.value
        cookies.removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        if(view==null) return
        WebView.setWebContentsDebuggingEnabled(false)
        challenge.value=false
        view.stopLoading()
        view.loadUrl("about:blank")
        view.clearHistory()
        view.clearCache(true)
    }
    fun dispose(){
        clear()
        attached.value?.destroy()
        attached.value=null
    }
    suspend fun start(){
        stage="Opening ECAP"
        clear()
        suspendCancellableCoroutine<Unit>{ c->cookies.removeAllCookies{if(c.isActive)c.resume(Unit)} }
        network=false
        rejected=false
        rendererLost.value=false
        val view=attached.value ?: createView().also { attached.value=it }
        view.loadUrl(LOGIN)
    }
    suspend fun call(op:String="snapshot",args:JSONObject=JSONObject()):JSONObject {
        if(rendererLost.value) fail("Android closed the portal web session. Sign in again.",Status.SESSION_EXPIRED)
        val view=attached.value ?: return JSONObject()
        if(network) fail("Could not load ECAP. Check your connection and retry.",Status.NETWORK_ERROR)
        if(rejected) {
            rejected=false
            fail("ECAP rejected the login. Check your credentials.",Status.SESSION_EXPIRED)
        }
        if(!trusted(Uri.parse(view.url.orEmpty()))) return JSONObject()
        stage=when(op){
            "auth"->"Waiting for the student menu"
            "login"->"Submitting sign-in"
            "profile"->"Verifying your profile"
            "open"->"Opening the ECAP module"
            "period","filter"->"Requesting attendance"
            else->stage
        }
        val value=withTimeoutOrNull(12000){
            suspendCancellableCoroutine<String?> { c ->
                view.evaluateJavascript("$script('$op',$args)"){if(c.isActive)c.resume(it)}
            }
        }
        if(value.isNullOrBlank() || value=="null" || value=="undefined"){
            if(op=="snapshot" || op=="auth") return JSONObject()
            fail("$stage took too long. Please retry.",Status.NETWORK_ERROR)
        }
        if(value.length>1500000) fail("Portal response too large.")
        val obj=try{withContext(Dispatchers.Default){JSONObject(value)}}catch(_:JSONException){fail("$stage returned an unreadable response. Please retry.")}
        when(obj.optString("error")){
            "exclude"->fail("ECAP did not accept the subject filter. No attendance shown.")
            "mode"->fail("The selected ECAP attendance mode is unavailable.")
            "identity"->fail("ECAP returned a different student.",Status.SESSION_EXPIRED)
            "origin"->fail("Browser left the ECAP path. No credentials sent to that page.")
            "form"->fail("The ECAP student form changed. Sign-in stopped.")
            "link"->fail("ECAP module link points outside the allowed host.")
            "date"->fail("The attendance form rejected the date format.")
        }
        challenge.value=obj.optBoolean("challenge")
        return obj
    }
}

class PortalConnectorManager(val browser:EcapBrowserConnector) {
    var available=setOf<Module>()
    var menu=emptyList<String>()
    private suspend fun snapshot(auth:Boolean=false,details:Boolean=false):JSONObject {
        val o=browser.call("snapshot",JSONObject().put("details",details))
        if(!auth && o.optBoolean("login")) fail("Session expired. Sign in again.",Status.SESSION_EXPIRED)
        o.optJSONArray("names")?.let { names->
            val keys=names.strings().toSet()
            available=available+Module.entries.filter{m->m.keys.any{it in keys}}
        }
        return o
    }
    var related=emptyMap<Module,Record>()
    private fun readProfile(o:JSONObject,roll:String):Record? {
        val p=o.pages().firstOrNull{it.has("fields")} ?: return null
        val fields=p.getJSONArray("fields").table()
        val id=fields.singleOrNull{it.first().equals("RollNo",true)}?.last() ?: return null
        if(!id.equals(roll,true)) fail("Student identity mismatch.",Status.SESSION_EXPIRED)
        if(fields.none{it.first()=="Name" && it.last().isNotBlank()}) return null
        val grades=p.getJSONArray("grades").table()
        val history=p.getJSONArray("history").table()
        related=buildMap {
            if(grades.isNotEmpty() && grades.all{it.size==3 && it[0].isNotBlank() && it[1].isNotBlank()})
                put(Module.MARKS,Record(listOf(listOf("Subject","Grade","Credits"))+grades))
            if(history.isNotEmpty() && history.all{it.size==3 && (it[2].toIntOrNull() ?: -1) in 0..(it[1].toIntOrNull() ?: -1)})
                put(Module.HISTORY,Record(listOf(listOf("Semester","Held","Attended"))+history))
            if(p.optBoolean("noBacklogs")) put(Module.BACKLOGS,Record(emptyList(),empty=true))
        }
        available=available+related.keys
        val sections=p.getJSONArray("sections")
        return Record(fields,sections=List(sections.length()){i->
            val section=sections.getJSONObject(i)
            val title=when(val id=section.getString("id")){
                "BioData"->"Bio-data"
                "Present"->"Performance • Present"
                "Past"->"Performance • Past"
                "HostelDetails"->"Transport details"
                "DisciplinaryAction"->"Disciplinary action"
                else->id
            }
            ProfileSection(title,section.getJSONArray("lines").table())
        })
    }

    private suspend fun verifiedProfile(roll:String,details:Boolean):Record {
        // Reopen the read-only Profile control once if a frame or its Ajax response stalled.
        repeat(2){attempt->
            if(attempt>0) delay(1200)
            open(Module.PROFILE)
            var requested=false
            repeat(19){step->
                delay(if(step<5) 400 else 850)
                val page=snapshot(details=details)
                readProfile(page,roll)?.let{return it}
                if(!requested && page.pages().any{it.has("fields")}){
                    val result=browser.call("profile",JSONObject().put("roll",roll))
                    requested=result.optBoolean("sent")
                }
            }
        }
        fail("ECAP did not return a matching roll number and name. Retry profile verification.")
    }
    suspend fun signIn(roll:String,password:String,onSubmit:()->Unit):Record {
        available=emptySet()
        related=emptyMap()
        menu=emptyList()
        browser.start()
        var submitted=false
        var verification=false
        repeat(65){step->
            delay(if(step<8) 350 else 750)
            val page=browser.call("auth")
            if(page.optBoolean("challenge")){
                verification=true
                return@repeat
            }
            if(page.optBoolean("login")){
                if(!submitted){
                    onSubmit()
                    val response=browser.call("login",JSONObject().put("roll",roll).put("secret",password))
                    if(!response.optBoolean("sent")) fail("The student login form was not ready. Please retry.")
                    submitted=true
                } else if(!page.optBoolean("pending") || page.optBoolean("invalid")){
                    fail("ECAP returned to sign-in. Check your credentials.",Status.SESSION_EXPIRED)
                }
            } else if((submitted || verification) && page.has("items")){
                val names=page.getJSONArray("names").strings()
                if(names.none{it in Module.PROFILE.keys}) return@repeat
                available=Module.entries.filter{module->module.keys.any{it in names}}.toSet()
                menu=page.getJSONArray("items").strings()
                return verifiedProfile(roll,false)
            }
        }
        fail(if(submitted)"ECAP did not load the student menu. Please retry." else "ECAP did not load the sign-in form. Please retry.",Status.NETWORK_ERROR)
    }
    private suspend fun open(module:Module){
        val result=browser.call("open",JSONObject().put("names",JSONArray(module.keys)))
        if(result.optBoolean("login")) fail("Session expired. Sign in again.",Status.SESSION_EXPIRED)
        if(!result.optBoolean("sent")) fail("No "+module.title+" control found on this ECAP page.",Status.MODULE_UNAVAILABLE)
    }
    suspend fun fetch(module:Module,roll:String,start:String,filter:AttendanceFilter,end:String=today()):Record {
        snapshot()
        if(module in listOf(Module.PROFILE,Module.MARKS,Module.HISTORY,Module.BACKLOGS)){
            val r=verifiedProfile(roll,module==Module.PROFILE)
            if(module==Module.PROFILE) return r
            return related[module] ?: fail("Profile did not include "+module.title+".",Status.MODULE_UNAVAILABLE)
        }
        val attendance=module==Module.ATTENDANCE
        open(module)
        var searched=false
        var period=false
        var filtered=false
        var from=start
        val mode=filter.mode
        val params=JSONObject().put("mode",mode.name).put("exclude",filter.exclude)
        if(attendance && mode==AttendanceMode.Monthly){
            if(!validDate("01/"+filter.month,end)) fail("Enter a valid month in MM/YYYY format.")
            params.put("month",filter.month.take(2)).put("year",filter.month.takeLast(4))
        }
        repeat(if(attendance) 32 else 15){
            delay(if(it<6) 450 else 900)
            if(module==Module.RESOURCES && !searched){
                searched=browser.call("resources").optBoolean("sent")
                return@repeat
            }
            if(attendance && !period){
                period=browser.call("period",params).optBoolean("sent")
                return@repeat
            }
            val o=snapshot()
            for(p in o.pages()){
                val body=p.getString("text")
                val explicitEmpty=when(module){
                    Module.PENDING->p.optBoolean("pending") && body.contains("No Pending Assignments",true)
                    Module.ASSIGNMENTS->p.optBoolean("assignments") && !p.optBoolean("pending") && body.contains("No Assignments",true)
                    Module.LIBRARY->p.optBoolean("library") && body.contains("No issue books",true)
                    Module.RESOURCES->p.optBoolean("resources") && body.contains("No data found",true)
                    else->false
                }
                if(explicitEmpty) return Record(emptyList(),empty=true)
                if(module==Module.REGISTER && body.contains("Invalid roll.no/database error",true))
                    fail("ECAP academic register reported an invalid roll number or database error.")
                if(module==Module.TIMETABLE && p.optBoolean("timetable") && it>=10){
                    val headers=p.tables().singleOrNull{t->t.size==1 && t.first().firstOrNull()=="Day of week"}
                        ?.first()?.drop(1)?.filter{it.isNotBlank()}
                    if(!headers.isNullOrEmpty()){
                        return Record(listOf(listOf("Period heading"))+headers.map{listOf(it)},
                            range="ECAP supplied period headings only. No weekday classes could be verified.")
                    }
                }
                if(module==Module.CALENDAR){
                    p.tables().firstOrNull{semesterStart(it,end)!=null}?.let{return Record(it)}
                    continue
                }
                if(attendance){
                    if(p.optString("mode")!="rad"+mode.name) continue
                    if(!filtered){
                        if(mode==AttendanceMode.Period && from.isBlank()) from=Regex("""(?i)current semester start date\s*:?\s*(\d{2}/\d{2}/\d{4})""").find(body)?.groupValues?.get(1).orEmpty()
                        if(mode==AttendanceMode.Period && !validDate(from,end)) fail("Enter the actual semester start date in DD/MM/YYYY format.")
                        if(mode==AttendanceMode.Period) params.put("from",from).put("to",end)
                        if(!browser.call("filter",params).optBoolean("sent"))
                            fail("Attendance filter button was not found.")
                        filtered=true
                        break
                    }
                    fun matches(key:String,date:String)=p.getString(key) in listOf(date,date.replace('/','-'),date.split('/').reversed().joinToString("-"))
                    if(!p.has("exclude") || p.getBoolean("exclude")!=filter.exclude || !p.optBoolean("changed")) continue
                    if(mode==AttendanceMode.Period && (!matches("from",from)||!matches("to",end)||!body.contains(from)||!body.contains(end))) continue
                    val table=p.tables().singleOrNull{subjects(it)!=null}
                    if(table!=null && reportMatches(p.optString("report"),roll)) return Record(table,range=filter.label(from,end),
                        period=if(mode==AttendanceMode.Period) GuardRange(from,end,filter.exclude) else null,
                        source=p.optString("source").takeIf{it.matches(Regex("/ecap/[a-zA-Z0-9_./-]+"))}
                            ?.let{"http://115.245.45.2"+it}.orEmpty())
                    if(p.optBoolean("empty") && p.tables().isEmpty()) return Record(emptyList(),range=filter.label(from,end),empty=true)
                } else if(module!=Module.PROFILE) {
                    val table=p.tables().firstOrNull{ t->
                        module.accepts(t) &&
                        module.keys.any{key->body.lowercase().replace(Regex("[^a-z0-9]"),"").contains(key)} &&
                        !p.optBoolean("empty")
                    }
                    if(table!=null) return Record(table)
                }
            }
        }
        fail(if(filtered) "No fresh attendance table matched the selected dates." else "Could not validate "+module.title+" on ECAP.")
    }
}
