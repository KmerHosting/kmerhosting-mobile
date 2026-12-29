package com.kmerhosting.app.ui.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.nav.OnBack
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.auth.Session
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch

/** Asks for the second factor of a customer who has just signed in. */
@Composable
fun CodeFlow(session: Session) {
    val kmer = LocalKmer.current
    val scope = rememberCoroutineScope()
    CodeStep(
        session.factors,
        confirm = { factor, code ->
            // The app may have been closed for hours on this page: the first token is renewed when it is too old.
            kmer.sessions.accessToken()
            val current = kmer.sessions.session ?: session
            try {
                kmer.sessions.save(kmer.auth.confirmCode(current, factor, code))
            } catch (error: ApiError) {
                if (error.status == 401 || error.code == "session_not_found") kmer.sessions.end()
                throw error
            }
        },
        onOther = {
            kmer.store.clear()
            scope.launch { kmer.sessions.signOut() }
        },
    )
}

/** The page and its rules, for a sign-in or for a new password. [confirm] throws when the code is refused. */
@Composable
internal fun CodeStep(factors: List<Session.Factor>, confirm: suspend (factorId: String, code: String) -> Unit, onOther: () -> Unit) {
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val main = remember(factors) { factors.firstOrNull { !it.name.contains("backup", ignoreCase = true) } ?: factors.firstOrNull() }
    val backup = remember(factors) { factors.firstOrNull { it.id != main?.id } }
    var onBackup by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var refused by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        val factor = (if (onBackup) backup else main) ?: return
        if (busy || code.length != CODE_LENGTH) return
        if (!platform.online()) return toasts.show(Mood.Error, t("This action needs a connection. Nothing was sent."))
        busy = true
        scope.launch {
            try {
                confirm(factor.id, code)
            } catch (error: ApiError) {
                if (error.status in setOf(400, 403, 422) && error.code.startsWith("mfa_")) refused = true
                else if (error.status != 401) toasts.show(Mood.Error, failureText(error))
            } finally {
                busy = false
            }
        }
    }

    fun change(typed: String) {
        code = typed
        refused = false
        if (typed.length == CODE_LENGTH) submit()
    }

    val back = {
        if (onBackup) {
            onBackup = false
            change("")
        } else onOther()
    }
    OnBack(action = back)
    CodeScreen(
        code, if (refused) t("This code was not accepted. Enter the newest one.") else null, busy, back,
        if (backup == null || onBackup) null else ({
            onBackup = true
            change("")
        }),
        onOther, ::submit, ::change,
    )
}
