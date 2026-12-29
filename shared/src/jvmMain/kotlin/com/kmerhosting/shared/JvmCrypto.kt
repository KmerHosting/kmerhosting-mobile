package com.kmerhosting.shared

import com.kmerhosting.shared.auth.Crypto
import java.security.MessageDigest
import java.security.SecureRandom

object JvmCrypto : Crypto {
    private val source = SecureRandom()
    override fun random(size: Int) = ByteArray(size).also(source::nextBytes)
    override fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
    override fun sha1(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-1").digest(bytes)
}
