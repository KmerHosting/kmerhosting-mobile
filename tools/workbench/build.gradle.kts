// Draws the real screens of the app on a computer, to compare them with the approved designs.
// Compose 1.5.12 for desktop is the last one that needs nothing outside Maven Central.
plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.compose") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    application
}

repositories { mavenCentral() }

val compose = "1.5.12"
dependencies {
    implementation("org.jetbrains.compose.foundation:foundation-desktop:$compose")
    implementation("org.jetbrains.compose.ui:ui-desktop:$compose")
    implementation("org.jetbrains.compose.animation:animation-desktop:$compose")
    implementation("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.7.85.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("io.ktor:ktor-client-okhttp:3.6.3")
    implementation("io.ktor:ktor-client-websockets:3.6.3")
    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("io.ktor:ktor-client-mock:3.6.3")
}

sourceSets {
    main { kotlin.srcDirs("src/main/kotlin", "src/gallery/kotlin", "../../shared/src/commonMain/kotlin", "../../shared/src/jvmMain/kotlin", "../../app/src/main/kotlin/com/kmerhosting/app/ui") }
    test { kotlin.srcDirs("src/test/kotlin", "../../shared/src/commonTest/kotlin") }
}

kotlin { compilerOptions { suppressWarnings = true; freeCompilerArgs.add("-Xexpect-actual-classes") } }
application { mainClass = "MainKt" }
tasks.named<JavaExec>("run") {
    workingDir = rootDir
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "1500m"
}
tasks.test {
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "1500m"
}
