package com.kmerhosting.shared.auth

import com.kmerhosting.shared.net.json
import com.kmerhosting.shared.net.str
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Serializable
data class Session(
    val accessToken: String,
    val refreshToken: String,
    /** Seconds since 1970. */
    val expiresAt: Long,
    val userId: String,
    val email: String,
    /** Verified authenticators (two-factor), empty when it is off. */
    val factors: List<Factor> = emptyList(),
    /** "suspended" when KmerHosting suspended the account. */
    val accountStatus: String? = null,
) {
    @Serializable
    data class Factor(val id: String, val name: String)

    /** aal1: password or Google only. aal2: the six-digit code was given too. */
    val level: String get() = claims(accessToken)?.str("aal") ?: "aal1"
    val needsCode: Boolean get() = factors.isNotEmpty() && level != "aal2"
}

@OptIn(ExperimentalEncodingApi::class)
internal fun claims(jwt: String) = runCatching {
    val part = jwt.split('.')[1]
    json.parseToJsonElement(Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(part).decodeToString()).jsonObject
}.getOrNull()

/** Encrypted storage of the phone. Implementations never write to a log or a backup. */
interface SecretStore {
    fun read(name: String): String?
    fun write(name: String, value: String?)
}

/** Ordinary settings of the app (theme, language, last sync). Never a token. */
interface Prefs {
    fun get(name: String): String?
    fun set(name: String, value: String?)
}

interface Crypto {
    fun random(size: Int): ByteArray
    fun sha256(bytes: ByteArray): ByteArray
    fun sha1(bytes: ByteArray): ByteArray
}

interface Clock {
    /** Milliseconds since 1970. */
    fun now(): Long
}
