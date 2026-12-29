package com.kmerhosting.shared.crash

import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.NoAnswer
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.net.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject

class CrashReportsTest {
    private val place = CrashPlace("android", "1.0.0", 42, "15", "Pixel 8")

    private fun trace(message: String) = """
        java.lang.IllegalStateException: $message
        	at com.kmerhosting.app.ui.home.HomeScreenKt.Home(HomeScreen.kt:42)
        	at a.b.c(Unknown Source:12)
        aicha@agence.example wrote this line
        Caused by: java.io.IOException: https://example.com/?token=secret
        	at okhttp3.Call.execute(SourceFile:7)
        	... 12 more
    """.trimIndent()

    @Test
    fun nothingOfTheCustomerLeaves() {
        val secret = "No access for aicha@agence.example at 41.202.0.1 on agence-nguemo.com, token eyJhbGciOi.J9x and 'Aicha Nguemo' +237670000000: index 5 of 3 in com.kmerhosting.app.ui.App"
        val text = CrashReport.text(place, trace(secret), 1_798_536_240_000L)
        listOf("aicha", "Aicha", "41.202", "agence", "eyJ", "670000", "token=", "https:", "secret").forEach { assertFalse(it in text, "$it in $text") }
        assertEquals("java.lang.IllegalStateException: No access for … at … on … token … and … index 5 of 3 in com.kmerhosting.app.ui.App", CrashReport.message(trace(secret)))
        assertEquals(
            listOf(
                "java.lang.IllegalStateException", "\tat com.kmerhosting.app.ui.home.HomeScreenKt.Home(HomeScreen.kt:42)", "\tat a.b.c(Unknown Source:12)",
                "Caused by: java.io.IOException", "\tat okhttp3.Call.execute(SourceFile:7)", "\t... 12 more",
            ),
            CrashReport.stack(trace(secret)).lines(),
        )
        assertEquals("java.lang.StackOverflowError", CrashReport.message("java.lang.StackOverflowError\n\tat a.b.c(X:1)"))
        assertEquals("a.B: Unexpected token at offset 5 JSON", CrashReport.message("a.B: Unexpected token at offset 5 JSON input: {name:Aicha}"))
    }

    @Test
    fun fieldsAndLimitsOfTheServer() {
        val long = "x: " + "word ".repeat(400) + "\n" + "\tat a.b.c(SourceFile:1)\n".repeat(2_000)
        val report = json.parseToJsonElement(CrashReport.text(place, long, 1_798_536_240_000L)).jsonObject
        assertEquals(setOf("platform", "versionName", "versionCode", "osVersion", "device", "message", "stack", "occurredAt"), report.keys)
        assertEquals("42", report["versionCode"].toString())
        assertEquals("\"2026-12-29T09:24:00Z\"", report["occurredAt"].toString())
        assertEquals(500, CrashReport.message(long).length)
        assertTrue(CrashReport.stack(long).length in 15_900..16_000)
        assertTrue(CrashReport.stack(long).endsWith("(SourceFile:1)"))
    }

    private var status: Int? = 200
    private var now = 1_798_536_240_000L
    private val sent = mutableListOf<HttpRequest>()
    private var kept: String? = null
    private val http = object : HttpEngine {
        override suspend fun send(request: HttpRequest): HttpResponse {
            val status = status ?: throw NoAnswer()
            sent += request
            return HttpResponse(status, emptyMap(), ByteArray(0))
        }
        override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = throw NoAnswer()
    }
    private val file = object : CrashFile {
        override fun read() = kept
        override fun write(text: String?) { kept = text }
    }
    private val prefs = object : Prefs {
        val values = mutableMapOf<String, String?>()
        override fun get(name: String) = values[name]
        override fun set(name: String, value: String?) { values[name] = value }
    }
    private val reports = CrashReports(http, file, prefs, object : Clock { override fun now() = this@CrashReportsTest.now }, "KmerHosting/1.0.0")

    @Test
    fun sentOnceWithoutASession() = runTest {
        reports.send()
        assertTrue(sent.isEmpty())
        kept = "{}"
        reports.send()
        reports.send()
        assertTrue(sent.single().url.endsWith("/functions/v1/mobile-reports/crash"))
        assertFalse("Authorization" in sent.single().headers)
        assertNull(kept)
    }

    @Test
    fun waitsForTheNetworkAndGivesUpWhenNobodyTakesIt() = runTest {
        for (later in listOf(null, 429, 503)) {
            kept = "{}"
            status = later
            reports.send()
            assertNotNull(kept)
        }
        for (never in listOf(404, 400)) {
            kept = "{}"
            status = never
            reports.send()
            assertNull(kept)
        }
    }

    @Test
    fun aFewADayAtMost() = runTest {
        repeat(8) { kept = "$it"; reports.send() }
        assertEquals(5, sent.size)
        now += 86_400_000L
        reports.send()
        assertEquals("7", sent.last().body)
        assertNull(kept)
    }
}
