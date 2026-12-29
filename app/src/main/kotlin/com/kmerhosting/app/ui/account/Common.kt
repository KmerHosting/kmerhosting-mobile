package com.kmerhosting.app.ui.account

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.Settings
import com.kmerhosting.app.ui.accountState
import com.kmerhosting.app.ui.common.tooManyText
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.Navigator
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.Platform
import com.kmerhosting.shared.Kmer
import com.kmerhosting.shared.account.LanguageSync
import com.kmerhosting.shared.account.Profile
import com.kmerhosting.shared.account.ProfileApi
import com.kmerhosting.shared.auth.SessionManager
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** For what must finish after its screen is gone: a language choice, a sign-out, a deletion. */
internal val background by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main) }

/** Sentence for a refusal or a failure, after an action. */
internal fun failure(error: ApiError): String = when {
    error.offline -> t("Connection lost.")
    error.tooMany -> tooManyText(error)
    error.forbidden -> t("Access denied")
    error.status in 400..499 && error.code !in KNOWN && error.text.isNotBlank() -> error.text
    else -> t("Something went wrong")
}

private val KNOWN = setOf("empty_profile", "profile_update_failed", "invalid_profile_image", "profile_image_too_large", "session_expired", "session_required")

/** Lets an action start only with a network. Without one, the window of [OfflineWindow] offers another try. */
internal class Gate(private val platform: Platform) {
    var waiting: (() -> Unit)? by mutableStateOf(null)

    fun run(action: () -> Unit) {
        waiting = if (platform.online()) null else action
        if (waiting == null) action()
    }
}

@Composable
internal fun rememberGate(): Gate {
    val platform = LocalPlatform.current
    return remember(platform) { Gate(platform) }
}

@Composable
internal fun BoxScope.OfflineWindow(gate: Gate) {
    val action = gate.waiting ?: return
    Modal(
        t("You are offline"),
        listOf(ModalButton(t("Close"), Kind.Outline) { gate.waiting = null }, ModalButton(t("Try again")) { gate.run(action) }),
        onClose = { gate.waiting = null },
    ) { ModalText(t("This action needs a connection. Nothing was sent.")) }
}

/** Profile of the signed-in person. On their own account it is already known; on somebody else's it is read here. */
internal class OwnProfile(val value: Profile?, val failed: Boolean, val retry: () -> Unit, val save: (Profile) -> Unit)

@Composable
internal fun ownProfile(): OwnProfile {
    val kmer = LocalKmer.current
    val state = accountState()
    if (state.open == null) return OwnProfile(state.data?.summary?.profile, state.data == null && state.error != null, { background.launch { kmer.store.refresh() } }) { kmer.keep(it) }
    var profile by remember { mutableStateOf<Profile?>(null) }
    var failed by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    LaunchedEffect(round) {
        failed = false
        try {
            profile = ProfileApi(kmer.backend).own()
        } catch (_: ApiError) {
            failed = true
        }
    }
    return OwnProfile(profile, failed, { round++ }) { profile = it }
}

/** Shows a saved profile everywhere at once. */
internal fun Kmer.keep(profile: Profile) {
    if (store.state.value.open == null) store.change { it.copy(summary = it.summary.copy(profile = profile)) }
}

/** Sign-out: nothing of the customer stays on the phone, even when the server cannot be told. */
internal fun leave(kmer: Kmer, settings: Settings, nav: Navigator) {
    background.launch {
        launch { kmer.sessions.signOut() }
        kmer.sessions.state.first { it == SessionManager.State.SignedOut }
        LanguageSync(kmer.prefs, kmer.account).forget()
        settings.lock(false)
        kmer.store.clear()
        nav.reset()
    }
}
