package com.example.live

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ui.theme.StudentPortalTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class AdaptiveControlsTest {
    @get:Rule val rule = createEmptyComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun attendanceControlsRemainReachableAcrossLogicalWidthsAndTextScales() {
        val widths = listOf(320,360,393,411,480,600,840)
        val scales = listOf(.85f,1f,1.15f,1.3f,1.5f,2f)
        val labels = listOf("Overview","History","Changes","Evidence")
        val configuration = mutableStateOf(Triple(320, 1f, false))
        val selected = mutableStateOf(0)
        val reportFixture = mutableStateOf(false)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val app=instrumentation.targetContext.applicationContext as Application
        val resumed=CountDownLatch(1)
        var host:ComponentActivity?=null
        val listener=object:Application.ActivityLifecycleCallbacks{
            override fun onActivityResumed(activity:Activity){
                if(activity.javaClass==ComponentActivity::class.java){
                    host=activity as ComponentActivity
                    resumed.countDown()
                }
            }
            override fun onActivityCreated(activity:Activity,savedInstanceState:Bundle?)=Unit
            override fun onActivityStarted(activity:Activity)=Unit
            override fun onActivityPaused(activity:Activity)=Unit
            override fun onActivityStopped(activity:Activity)=Unit
            override fun onActivitySaveInstanceState(activity:Activity,outState:Bundle)=Unit
            override fun onActivityDestroyed(activity:Activity)=Unit
        }
        app.registerActivityLifecycleCallbacks(listener)
        try {
            val shell=instrumentation.uiAutomation.executeShellCommand(
                "am start -W -n "+app.packageName+"/androidx.activity.ComponentActivity"
            )
            ParcelFileDescriptor.AutoCloseInputStream(shell).use { it.readBytes() }
            check(resumed.await(15,TimeUnit.SECONDS)) { "Fixture activity did not resume" }
        } finally { app.unregisterActivityLifecycleCallbacks(listener) }
        val activity=checkNotNull(host)
        instrumentation.runOnMainSync { activity.setContent {
            val (width,scale,dark) = configuration.value
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val pixels = constraints.maxWidth.toFloat()
                CompositionLocalProvider(LocalDensity provides Density(pixels/width, scale)) {
                    StudentPortalTheme(dark) {
                        Surface(Modifier.fillMaxWidth().testTag("test-surface"), color=MaterialTheme.colorScheme.background) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                if (reportFixture.value) {
                                    SubjectReport(listOf(Subject("Synthetic subject A",Count(8,10)),Subject("Synthetic subject B",Count(2,10))),75)
                                    Panel { AttendanceTrend(listOf(TrendPoint(1,60.0,"Day one"),TrendPoint(2,80.0,"Day two"))) }
                                } else {
                                Text("Attendance Guard", style=MaterialTheme.typography.headlineLarge)
                                Segments(labels,selected.value){selected.value=it}
                                AdaptiveColumns(142,first={Text("Semester start")},second={Text("Verified through today")})
                                PrimaryAction("Refresh attendance", Module.ATTENDANCE.symbol()){}
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        for(width in widths) for(scale in scales){
            rule.runOnIdle { configuration.value=Triple(width,scale,scale>1.3f);selected.value=0 }
            for(label in labels) rule.onNodeWithText(label).assertIsDisplayed().assertHasClickAction()
            rule.onNodeWithText("Evidence").performClick()
            rule.runOnIdle { assertEquals(3, selected.value) }
            rule.onNodeWithText("Refresh attendance").assertIsDisplayed().assertHasClickAction()
            if((width==320 && scale==2f) || (width==411 && scale==1f) || (width==840 && scale==1f)){
                val bitmap=rule.onNodeWithTag("test-surface").captureToImage().asAndroidBitmap()
                File(app.cacheDir,"adaptive-$width.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            }
        }
        rule.runOnIdle { configuration.value=Triple(393,1f,false);reportFixture.value=true }
        rule.onNodeWithText("Synthetic subject A").assertIsDisplayed()
        rule.onNodeWithText("Table").performClick()
        rule.onNodeWithText("Held").assertExists()
        rule.onNodeWithText("Chart").performClick()
        val report=rule.onNodeWithTag("test-surface").captureToImage().asAndroidBitmap()
        File(app.cacheDir,"attendance-redesign.png").outputStream().use { report.compress(Bitmap.CompressFormat.PNG,100,it) }
        rule.onNodeWithText("Earlier point").performScrollTo().performClick()
        rule.onNodeWithText("Day one").assertExists()
        rule.onNodeWithText("60.00%").assertExists()
        rule.runOnIdle { activity.finish() }
    }
}
