package com.kmerhosting.app

import android.app.Application
import com.kmerhosting.app.platform.AndroidCache
import com.kmerhosting.app.platform.AndroidPrefs
import com.kmerhosting.app.platform.KeystoreSecrets
import com.kmerhosting.app.platform.userAgent
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.JvmCrypto
import com.kmerhosting.shared.KtorEngine
import com.kmerhosting.shared.auth.Clock

class KmerApplication : Application() {
    /** One shared part for the screens and for the background check: one session, one refresh at a time. */
    val kmer: Kmer by lazy {
        Kmer(KtorEngine(), KeystoreSecrets(this), AndroidPrefs(this), AndroidCache(this), object : Clock { override fun now() = System.currentTimeMillis() }, JvmCrypto, userAgent())
    }
}
