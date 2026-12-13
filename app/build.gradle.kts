import groovy.json.JsonOutput
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val signingValues = listOf("BITS_RELEASE_STORE_FILE", "BITS_RELEASE_STORE_PASSWORD",
    "BITS_RELEASE_KEY_ALIAS", "BITS_RELEASE_KEY_PASSWORD").associateWith { providers.environmentVariable(it).orNull }
val useReleaseKey = signingValues.values.all { !it.isNullOrBlank() }
require(useReleaseKey || signingValues.values.all { it.isNullOrBlank() }) {
    "Set all four BITS_RELEASE signing environment variables, or leave all unset for unsigned builds."
}

android {
    namespace = "com.example"
    compileSdk = 36

    defaultConfig {
        applicationId = "in.vizag.bits.student"
        minSdk = 24
        targetSdk = 36
        versionCode = 4
        versionName = "1.2.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    sourceSets.getByName("main").java.srcDir("src/main/live")

    signingConfigs {
        if (useReleaseKey) {
            create("production") {
                storeFile = rootProject.file(requireNotNull(signingValues["BITS_RELEASE_STORE_FILE"]))
                storePassword = signingValues["BITS_RELEASE_STORE_PASSWORD"]
                keyAlias = signingValues["BITS_RELEASE_KEY_ALIAS"]
                keyPassword = signingValues["BITS_RELEASE_KEY_PASSWORD"]
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (useReleaseKey) signingConfig = signingConfigs.getByName("production")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug { applicationIdSuffix = ".debug" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        jvmToolchain(17)
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

}

tasks.register("releaseInventory") {
    val output = layout.buildDirectory.file("reports/release.cdx.json")
    doLast {
        val modules = configurations.getByName("releaseRuntimeClasspath").resolvedConfiguration
            .resolvedArtifacts.map { it.moduleVersion.id }.distinct().sortedBy { it.toString() }
        val components = modules.map {
            mapOf("type" to "library", "group" to it.group, "name" to it.name,
                "version" to it.version, "purl" to "pkg:maven/${it.group}/${it.name}@${it.version}")
        }
        val bom = mapOf("bomFormat" to "CycloneDX", "specVersion" to "1.5",
            "version" to 1, "components" to components)
        output.get().asFile.apply {
            parentFile.mkdirs()
            writeText(JsonOutput.toJson(bom))
        }
    }
}

