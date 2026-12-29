package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.MessagePage
import com.kmerhosting.app.ui.components.Modal
import com.kmerhosting.app.ui.components.ModalButton
import com.kmerhosting.app.ui.components.ModalText
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.i18n.tn
import com.kmerhosting.app.ui.icons.Carbon

@Composable
fun SuspendedScreen(onSupport: () -> Unit, onSignOut: () -> Unit) = MessagePage(
    Carbon.Locked, t("Account suspended"), t("Your account is suspended. Contact support to know why and how to reactivate it."), onBack = onSignOut,
) {
    KhButton(t("Contact support"), Modifier.fillMaxWidth(), onClick = onSupport)
    Spacer(Modifier.height(20.dp))
    Link(t("Sign out"), onClick = onSignOut)
}

@Composable
fun TooManyAttemptsScreen(minutes: Int, onBack: () -> Unit) = MessagePage(
    Carbon.Time, t("Too many attempts"),
    tn(minutes, "For your security, wait 1 minute before you try again.", "For your security, wait {0} minutes before you try again."), onBack = onBack,
) { KhButton(t("Back to sign in"), Modifier.defaultMinSize(minWidth = 168.dp), Kind.Outline, onClick = onBack) }

/** Asked before anything is sent, so the customer knows that nothing waits for the network. */
@Composable
fun BoxScope.OfflineModal(onRetry: () -> Unit, onClose: () -> Unit) =
    Modal(t("You are offline"), listOf(ModalButton(t("Close"), Kind.Outline, onClick = onClose), ModalButton(t("Try again"), onClick = onRetry)), onClose) {
        ModalText(t("This action needs a connection. Nothing was sent."))
    }
