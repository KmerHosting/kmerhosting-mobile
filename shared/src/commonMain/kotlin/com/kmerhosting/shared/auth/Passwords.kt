package com.kmerhosting.shared.auth

import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.net.HttpRequest
import com.kmerhosting.shared.net.NoAnswer

/** What a KmerHosting password must contain. The server applies the same rule. */
enum class PasswordNeed { Length, Lowercase, Uppercase, Number, Symbol }

class Passwords(private val http: HttpEngine, private val crypto: Crypto) {

    /**
     * True when the password is in the public lists of stolen passwords (Pwned Passwords). Only the first
     * five characters of its SHA-1 leave the phone. Throws [ApiError] when the lists cannot be read.
     */
    suspend fun isLeaked(password: String): Boolean {
        val hash = crypto.sha1(password.encodeToByteArray()).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }.uppercase()
        val answer = try {
            http.send(HttpRequest("GET", "https://api.pwnedpasswords.com/range/${hash.take(5)}", mapOf("Add-Padding" to "true"), timeoutMillis = 15_000))
        } catch (_: NoAnswer) {
            throw ApiError(ApiError.NO_ANSWER)
        }
        if (answer.status != 200) throw ApiError("password_check_unavailable", status = answer.status)
        // Padding lines have a count of 0: they are not real passwords.
        return answer.text.lineSequence().any { line ->
            val (suffix, count) = line.trim().split(':').takeIf { it.size == 2 } ?: return@any false
            suffix == hash.drop(5) && count != "0"
        }
    }

    companion object {
        private const val SYMBOLS = "!@#$%^&*()_+-=[]{};'\\:\"|<>?,./`~"

        /** What is still missing; empty when the password is accepted. */
        fun missing(password: String): Set<PasswordNeed> = buildSet {
            if (password.length < 10) add(PasswordNeed.Length)
            if (password.none { it in 'a'..'z' }) add(PasswordNeed.Lowercase)
            if (password.none { it in 'A'..'Z' }) add(PasswordNeed.Uppercase)
            if (password.none { it in '0'..'9' }) add(PasswordNeed.Number)
            if (password.none { it in SYMBOLS }) add(PasswordNeed.Symbol)
        }
    }
}
