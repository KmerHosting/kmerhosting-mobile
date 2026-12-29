package com.kmerhosting.shared

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.auth.AuthApi
import com.kmerhosting.shared.auth.Clock
import com.kmerhosting.shared.auth.Crypto
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.auth.SecretStore
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.Backend
import com.kmerhosting.shared.net.HttpEngine
import com.kmerhosting.shared.store.AppStore
import com.kmerhosting.shared.store.Cache

/** The shared part of the app, built once by each platform with its own storage and network. */
class Kmer(
    val http: HttpEngine,
    val secrets: SecretStore,
    val prefs: Prefs,
    val cache: Cache,
    val clock: Clock,
    val crypto: Crypto,
    /** "KmerHosting/1.0.0 (Android 15; Pixel 8)": the name of this phone in the list of devices. */
    val userAgent: String,
) {
    val auth = AuthApi(http, clock, userAgent)
    val sessions = SessionManager(auth, secrets, clock)
    val backend = Backend(http, sessions, userAgent)
    val account = AccountApi(backend)
    val store = AppStore(account, backend, cache, clock)
}
