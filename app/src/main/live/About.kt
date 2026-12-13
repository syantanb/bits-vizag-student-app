package com.example.live

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig

@Composable
internal fun AboutStudentApp() {
    var showPrivacy by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Panel {
        Text("About BITS Vizag Student", style = type.titleLarge)
        Text("Version "+BuildConfig.VERSION_NAME)
        Text("An independent student project. Student records come from the college ECAP portal.")
        TextButton({showPrivacy=!showPrivacy}){Text(if(showPrivacy)"Hide privacy policy" else "Privacy policy")}
        if(showPrivacy) {
            Text("The app reads your profile, attendance, marks and other authorized records to display them. The college receives your login and report requests directly over unencrypted HTTP.")
            Text("Remember Login is optional and uses Android Keystore encryption. Signing out clears the saved login and session. Attendance Guard keeps encrypted history on this device after you enable it. Delete that history in Attendance Guard settings.")
            Text("The app has no analytics or advertising. Exports leave app storage when you choose to save or share them. You control who receives them.")
        }
        TextButton({showLicenses=!showLicenses}){Text(if(showLicenses)"Hide licenses" else "Open-source notices")}
        if(showLicenses) {
            Text("AndroidX, Compose, WorkManager and Kotlin libraries use the Apache 2.0 license. Inter uses the SIL Open Font License 1.1.")
            val license=remember { context.resources.openRawResource(com.example.R.raw.inter_license).bufferedReader().use { it.readText() } }
            Text(license,style=type.bodySmall)
            val apache=remember { context.resources.openRawResource(com.example.R.raw.apache_license).bufferedReader().use { it.readText() } }
            Text(apache,style=type.bodySmall)
        }
        Text("Support and feedback are handled by the person who shared this build. Include the version and a description of the issue.")
    }
}
