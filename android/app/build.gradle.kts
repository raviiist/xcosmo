import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val cfg = Properties().apply {
    val f = rootProject.file("app-config.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun cfgStr(key: String): String = "\"" + (cfg.getProperty(key) ?: "").trim().replace("\"", "") + "\""

android {
    namespace = "com.dhruvaxtechnologies.xcosmo"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dhruvaxtechnologies.xcosmo"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"

        buildConfigField("String", "FEED_BASE_URL", cfgStr("FEED_BASE_URL"))
        buildConfigField("String", "PLAY_URL", cfgStr("PLAY_URL"))
        buildConfigField("String", "PRIVACY_URL", cfgStr("PRIVACY_URL"))
        buildConfigField("String", "SUPPORT_EMAIL", cfgStr("SUPPORT_EMAIL"))
        buildConfigField("boolean", "DEV_UNLOCK", "false")
        buildConfigField("String", "FIREBASE_PROJECT_ID", cfgStr("FIREBASE_PROJECT_ID"))
        buildConfigField("String", "FIREBASE_APP_ID", cfgStr("FIREBASE_APP_ID"))
        buildConfigField("String", "FIREBASE_API_KEY", cfgStr("FIREBASE_API_KEY"))
        buildConfigField("String", "FIREBASE_SENDER_ID", cfgStr("FIREBASE_SENDER_ID"))
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", cfgStr("GOOGLE_WEB_CLIENT_ID"))
        buildConfigField("String", "ADMIN_EMAIL", cfgStr("ADMIN_EMAIL"))
    }

    signingConfigs {
        create("release") {
            val sf = project.findProperty("xc.storeFile") as String?
            if (sf != null) {
                storeFile = file(sf)
                storePassword = project.findProperty("xc.storePassword") as String?
                keyAlias = project.findProperty("xc.keyAlias") as String?
                keyPassword = project.findProperty("xc.keyPassword") as String?
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (project.findProperty("xc.storeFile") != null) signingConfig = signingConfigs.getByName("release")
        }
        // Exactly the release code (R8-minified) but debuggable-free and signed with the debug key, for the emulator test.
        create("qa") {
            initWith(getByName("release"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
        debug {
            if (project.findProperty("xc.storeFile") != null) signingConfig = signingConfigs.getByName("release")
        }
        // Developer's own copy: release code, everything unlocked, no trial. Separate application ID
        // (…xcosmo.dev) so it installs beside the Play version and can never be uploaded as the store app.
        create("devunlocked") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField("boolean", "DEV_UNLOCK", "true")
            // The developer edition has its own package (.dev), so its own Firebase App ID when set
            if (!cfg.getProperty("FIREBASE_APP_ID_DEV").isNullOrBlank())
                buildConfigField("String", "FIREBASE_APP_ID", cfgStr("FIREBASE_APP_ID_DEV"))
            matchingFallbacks += listOf("release")
            if (project.findProperty("xc.storeFile") != null) signingConfig = signingConfigs.getByName("release")
            else signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        noCompress += listOf("js", "json")
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-process:2.9.4")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.webkit:webkit:1.12.1")

    val camerax = "1.4.2"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    implementation("com.android.billingclient:billing-ktx:8.3.0")

    // Crash reports + developer health view (Firebase set up in code, no google-services.json)
    implementation(platform("com.google.firebase:firebase-bom:34.5.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    // Firebase swaps Guava's ListenableFuture for an empty stub; CameraX (Sky View) needs the real class
    implementation("com.google.guava:guava:33.4.8-android")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    testImplementation("junit:junit:4.13.2")
}
