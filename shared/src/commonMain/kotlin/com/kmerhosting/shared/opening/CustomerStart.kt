package com.kmerhosting.shared.opening

import com.kmerhosting.shared.account.AccountApi
import com.kmerhosting.shared.auth.Prefs
import com.kmerhosting.shared.format.Language
import com.kmerhosting.shared.net.ApiError
import com.kmerhosting.shared.store.AppStore
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Loads the account behind the opening, then keeps it fresh. One instance per signed-in customer. */
class CustomerStart(private val account: AccountApi, private val store: AppStore, private val prefs: Prefs) {
    private var profileReady = false

    /**
     * Shows at once what the phone knows of this customer. False when the data kept belonged to somebody else:
     * it is erased, and the open screens must be forgotten too.
     */
    fun open(userId: String): Boolean {
        if (prefs.get(OWNER) != userId) {
            forget()
            prefs.set(OWNER, userId)
            return false
        }
        if (store.state.value.data == null) store.restore()
        return true
    }

    /** Signed out: nothing of the customer stays. */
    fun forget() {
        store.clear()
        prefs.set(OWNER, null)
        prefs.set(SYNCED, null)
    }

    /** Reads the account again. [online]: the phone has a network. [shown] is the language on the screen; [show] changes it. */
    suspend fun load(online: Boolean, shown: () -> String, show: (String) -> Unit) = coroutineScope {
        val first = !profileReady
        // A new account has nothing to read before its profile exists.
        if (first && store.state.value.data == null) ensureProfile(shown(), online) else if (first) launch { ensureProfile(shown(), online) }
        store.refresh()
        if (store.state.value.error == null) {
            launch { store.loadAccounts() }
            launch { agreeOnLanguage(shown(), show) }
        }
    }

    private suspend fun ensureProfile(language: String, online: Boolean) {
        // Without an answer the reading that follows says why; the next one tries again.
        withTimeoutOrNull(if (online) 12_000 else 2_000) {
            try {
                account.ensureProfile(language)
                profileReady = true
            } catch (_: ApiError) {
            }
        }
    }

    private suspend fun agreeOnLanguage(shown: String, show: (String) -> Unit) {
        val state = store.state.value
        // On somebody else's account the summary carries the owner's profile, not the person's.
        val profile = state.data?.summary?.takeIf { state.open == null && it.member == null }?.profile ?: return
        val current = Language.of(profile.preferredLanguage)?.code ?: "en"
        val sync = syncLanguage(current, profile.preferredLanguageSource, prefs.get(CHOSEN), prefs.get(STORED), shown, prefs.get(SYNCED))
        sync.show?.let(show)
        val save = sync.save
        if (save == null) {
            prefs.set(SYNCED, current)
        } else {
            val saved = try {
                account.updateProfile(mapOf("preferred_language" to save, "preferred_language_source" to sync.source))
            } catch (_: ApiError) {
                return
            }
            store.change { it.copy(summary = it.summary.copy(profile = saved)) }
            prefs.set(SYNCED, save)
        }
        if (prefs.get(CHOSEN) == (save ?: current)) prefs.set(CHOSEN, null)
    }

    companion object {
        /** Choice made before the sign-in, saved in the profile right after it. */
        const val CHOSEN = "language.chosen"

        /** Written by the platform each time the language changes. */
        private const val STORED = "language"
        private const val SYNCED = "language.synced"
        private const val OWNER = "owner"
    }
}
