package com.kmerhosting.app.ui.vps

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.app.ui.platform.UnlockResult
import com.kmerhosting.app.ui.theme.Sub
import com.kmerhosting.shared.vps.VpsKind
import com.kmerhosting.shared.vps.VpsOutcome
import com.kmerhosting.shared.vps.VpsWork
import com.kmerhosting.shared.vps.acceptsPassword

data class RootPasswordView(
    val kind: VpsKind = VpsKind.Lxc,
    val password: String = "",
    val confirmation: String = "",
    /** The password breaks the rule written under its field. */
    val refused: Boolean = false,
    val different: Boolean = false,
    val busy: Boolean = false,
    /** The keyboard opens with the form. */
    val typing: Boolean = false,
    /** Workbench only. */
    val focused: Boolean = false,
)

@Composable
fun BoxScope.RootPasswordForm(view: RootPasswordView, onPassword: (String) -> Unit = {}, onConfirmation: (String) -> Unit = {}, onSend: () -> Unit = {}, onClose: () -> Unit = {}) =
    Sheet(t("Change root password"), onClose) {
        val rule = t(if (view.kind == VpsKind.Kvm) "At least 8 characters, with upper and lower case letters, 1 number and 2 symbols." else "10 to 128 characters.")
        Sub(t("The new password is applied immediately and is never displayed."), Modifier.padding(bottom = 16.dp))
        Field(
            view.password, onPassword, if (view.typing) Modifier.focusFirst() else Modifier, label = t("New root password"), entry = Entry.NewPassword, help = rule.takeIf { !view.different }, error = rule.takeIf { view.refused },
            enabled = !view.busy, action = ImeAction.Next, focused = view.focused,
        )
        Spacer(Modifier.height(16.dp))
        Field(
            view.confirmation, onConfirmation, label = t("Confirm password"), entry = Entry.NewPassword, error = t("Root password confirmation does not match.").takeIf { view.different },
            enabled = !view.busy, action = ImeAction.Done, onAction = onSend,
        )
        Spacer(Modifier.height(20.dp))
        KhButton(t("Change password"), Modifier.fillMaxWidth(), enabled = view.password.isNotEmpty() && view.confirmation.isNotEmpty(), busy = view.busy, onClick = onSend)
    }

/** "Change root password", above the page of the server. The owner of the phone is asked for first. */
@Composable
fun BoxScope.RootPasswordSheet(id: String, onClose: () -> Unit) {
    val store = openVps(id).store ?: return
    val state by store.state.collectAsState()
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    var allowed by remember { mutableStateOf(false) }
    val title = t("Change root password")
    LaunchedEffect(Unit) {
        if (!platform.unlockAvailable()) allowed = true
        else platform.unlock(title, state.detail?.hostname.orEmpty()) { if (it == UnlockResult.Unlocked) allowed = true else onClose() }
    }
    if (!allowed) return

    var view by remember { mutableStateOf(RootPasswordView(store.kind, typing = true)) }
    var offline by remember { mutableStateOf(false) }
    fun send() {
        when {
            view.password.isEmpty() || view.confirmation.isEmpty() -> Unit
            !acceptsPassword(store.kind, view.password) -> view = view.copy(refused = true)
            view.password != view.confirmation -> view = view.copy(different = true)
            !platform.online() -> offline = true
            else -> store.changePassword(view.password) { outcome ->
                val error = (outcome as? VpsOutcome.Failed)?.error
                when {
                    error == null -> {
                        // An answer that was lost says nothing about the password: the customer tries it, or changes it again.
                        if (outcome == VpsOutcome.Done) toasts.show(Mood.Ok, t("Root password changed. KmerHosting does not store it."))
                        onClose()
                    }
                    error.status == 400 -> view = view.copy(refused = true)
                    else -> toasts.show(Mood.Error, refusal(error))
                }
            }
        }
    }
    RootPasswordForm(
        view.copy(busy = state.work == VpsWork.Password),
        { view = view.copy(password = it, refused = false, different = false) }, { view = view.copy(confirmation = it, different = false) }, ::send,
    ) { if (state.work != VpsWork.Password) onClose() }
    if (offline) VpsOffline({ offline = false; send() }) { offline = false }
}
