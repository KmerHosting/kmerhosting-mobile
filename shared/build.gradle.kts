// Logic shared by the Android app and, later, the iPhone app: API, session, models, formats.
// Pure Kotlin in commonMain. The iOS targets are added with the iPhone project.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm()
    sourceSets {
        commonMain.dependencies {
            api(libs.coroutines.core)
            api(libs.serialization.json)
            implementation(libs.ktor.core)
            implementation(libs.ktor.websockets)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.okhttp)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.mock)
        }
    }
}
