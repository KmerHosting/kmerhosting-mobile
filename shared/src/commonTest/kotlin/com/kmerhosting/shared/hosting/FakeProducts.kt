package com.kmerhosting.shared.hosting

import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Crypto
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.HttpResponse
import com.kmerhosting.shared.net.Socket
import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.store.Cache

/** A phone with a signed-in customer; every call gets [answer], and is kept in [sent]. */
class FakeProducts(var status: Int = 200, var answer: String) : HttpEngine, SecretStore, Prefs, Cache, Clock, Crypto {
    val sent = mutableListOf<HttpRequest>()
    val files = mutableMapOf<String, String?>()

    override suspend fun send(request: HttpRequest): HttpResponse {
        sent += request
        return HttpResponse(status, emptyMap(), answer.encodeToByteArray())
    }

    override suspend fun socket(url: String, headers: Map<String, String>, protocol: String?): Socket = error("No socket")
    override fun read(name: String): String? =
        if (name == "session") json.encodeToString(Session.serializer(), Session("token", "refresh", 9_999_999_999, "u1", "aicha@example.com")) else files[name]
    override fun write(name: String, value: String?) { files[name] = value }
    override fun get(name: String): String? = null
    override fun set(name: String, value: String?) = Unit
    override fun clear() = files.clear()
    override fun now() = 1_000L
    override fun random(size: Int) = ByteArray(size)
    override fun sha256(bytes: ByteArray) = bytes
    override fun sha1(bytes: ByteArray) = bytes

    val kmer = Kmer(this, this, this, this, this, this, "test")
}
