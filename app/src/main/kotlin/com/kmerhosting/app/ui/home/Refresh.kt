package com.kmerhosting.app.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.platform.LocalPlatform
import kotlinx.coroutines.launch

/** [byHand]: the customer asked for the refresh that is running. */
class Refresh(val byHand: Boolean, val ask: () -> Unit)

private const val FRESH = 60_000L

/**
 * Keeps the account up to date while a first screen is shown: when it opens, when the app or the network comes
 * back, and when another account is opened.
 */
@Composable
fun rememberRefresh(): Refresh {
    val kmer = LocalKmer.current
    val toasts = LocalToasts.current
    val shown = LocalPlatform.current.inForeground()
    val online = LocalPlatform.current.isOnline()
    val account = accountState().open?.id
    val scope = rememberCoroutineScope()
    var byHand by remember { mutableStateOf(false) }

    LaunchedEffect(shown, online, account) {
        // What this phone already knows comes first.
        if (kmer.store.state.value.data == null) kmer.store.restore()
        val state = kmer.store.state.value
        val age = kmer.clock.now() - (state.data?.savedAt ?: 0)
        if (shown && (state.error != null || age > FRESH)) kmer.store.refresh()
    }
    LaunchedEffect(shown) { if (shown) kmer.store.loadAccounts() }

    return Refresh(byHand) {
        if (!byHand) scope.launch {
            byHand = true
            try {
                kmer.store.refresh()
            } finally {
                byHand = false
            }
            val state = kmer.store.state.value
            // Without data the screen says it; without network the banner does.
            if (state.data != null && state.error?.let { !it.offline && !it.sessionEnded } == true) toasts.show(Mood.Error, t("Unable to load your services"))
        }
    }
}
