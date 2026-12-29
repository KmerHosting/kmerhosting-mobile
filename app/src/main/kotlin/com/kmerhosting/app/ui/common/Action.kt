package com.kmerhosting.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.net.ApiError
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One thing a button does. Call it to start; made by [rememberAction]. */
@Stable
class Action internal constructor(
    private val scope: CoroutineScope,
    private val online: () -> Boolean,
    private val onError: suspend (ApiError) -> Unit,
    private val block: suspend () -> Unit,
) {
    /** Running: give it to `busy` of the button. */
    var busy by mutableStateOf(false)
        private set

    /** A second touch while it runs does nothing. Without a network nothing is sent, and the customer is told. */
    operator fun invoke() {
        if (busy) return
        if (!online()) {
            Offline.retry = ::invoke
            return
        }
        busy = true
        scope.launch {
            val failure = try {
                block()
                null
            } catch (stop: CancellationException) {
                throw stop
            } catch (error: ApiError) {
                error
            } catch (_: Exception) {
                // The server answered, but not what this version of the app can read.
                ApiError("unreadable_answer", status = 200)
            } finally {
                busy = false
            }
            if (failure != null) onError(failure)
        }
    }
}

/**
 * Runs one call that changes something, once at a time:
 * ```
 * val restart = rememberAction { api.restart(id); toasts.show(Mood.Ok, t("{0} restarted.", name)) }
 * KhButton(t("Restart"), busy = restart.busy) { restart() }
 * ```
 * A failure goes to [onError]; by default it is a red message at the bottom of the screen. An account closed by
 * its owner is not a failure of the action: the store is told, and [CommonWindows] says it. The action stops with
 * its screen: put in a store what must go on after it.
 */
@Composable
fun rememberAction(onError: ((ApiError) -> Unit)? = null, block: suspend () -> Unit): Action {
    val scope = rememberCoroutineScope()
    val store = LocalKmer.current.store
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val latest by rememberUpdatedState(block)
    val failed by rememberUpdatedState(onError ?: { toasts.show(Mood.Error, errorText(it)) })
    return remember(scope, platform) {
        Action(scope, platform::online, { if (it.code == "member_access_ended") store.refresh() else failed(it) }) { latest() }
    }
}
