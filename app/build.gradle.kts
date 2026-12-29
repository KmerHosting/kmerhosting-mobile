plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val appVersion = rootProject.file("version.txt").readText().trim()
// Number of commits: it only grows, and it is the same for the trial and the Play Store version.
val build = providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }.standardOutput.asText.get().trim().toInt()

android {
    namespace = "com.kmerhosting.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.kmerhosting.app"
        minSdk = 26
        targetSdk = 37
        versionCode = build
        versionName = appVersion
    }

    // Two keys, never in this repository: one for the trial versions, one that proves to Google Play who sends a
    // version. The key that signs what customers install is held by Google.
    val trialKey = System.getenv("TRIAL_KEYSTORE")?.let(::file)?.takeIf { it.exists() }
    val uploadKey = System.getenv("UPLOAD_KEYSTORE")?.let(::file)?.takeIf { it.exists() }
    signingConfigs {
        if (trialKey != null) create("trial") {
            storeFile = trialKey
            storePassword = System.getenv("TRIAL_KEYSTORE_PASSWORD")
            keyAlias = "trial"
            keyPassword = System.getenv("TRIAL_KEYSTORE_PASSWORD")
        }
        if (uploadKey != null) create("upload") {
            storeFile = uploadKey
            storePassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
            keyAlias = "upload"
            keyPassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.findByName("trial")
        }
    }

    // Debug only: the scenes of the workbench, to see every screen on a real Android without an account.
    sourceSets.getByName("debug").kotlin.directories.add(rootProject.file("tools/workbench/src/gallery/kotlin").path)

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Every language is in the app and changes at once, without a download.
    bundle { language { enableSplit = false } }
    packaging { resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/{AL2.0,LGPL2.1}") }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.work.runtime)
    implementation(libs.browser)
    implementation(libs.biometric)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    implementation(libs.webkit)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
