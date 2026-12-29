package com.kmerhosting.app

import android.app.Application
import com.kmerhosting.app.platform.Alerts
import com.kmerhosting.app.platform.AndroidCache
import com.kmerhosting.app.platform.AndroidPrefs
import com.kmerhosting.app.platform.Crashes
import com.kmerhosting.app.platform.KeystoreSecrets
import com.kmerhosting.app.platform.userAgent
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.JvmCrypto
import com.kmerhosting.shared.KtorEngine
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.vps.vps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KmerApplication : Application() {
    /** One shared part for the screens and for the background check: one session, one refresh at a time. */
    val kmer: Kmer by lazy {
        Kmer(KtorEngine(), KeystoreSecrets(this), AndroidPrefs(this), AndroidCache(this), object : Clock { override fun now() = System.currentTimeMillis() }, JvmCrypto, userAgent())
    }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        val crashes = Crashes(this).apply { watch() }
        // The portal session must be there to be closed, even when no server was opened.
        kmer.vps
        background.launch { crashes.send(kmer) }
        background.launch { Alerts.follow(this@KmerApplication, kmer) }
    }
}
