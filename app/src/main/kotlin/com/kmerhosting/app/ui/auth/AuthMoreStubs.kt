package com.kmerhosting.app.ui.auth

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.kmerhosting.shared.auth.Session

// Held by the other half of the sign-in until both are merged; this file is then deleted.
@Composable fun RegisterFlow(onSignIn: () -> Unit, onLanguage: () -> Unit, onGoogle: () -> Unit, onGithub: () -> Unit, over: @Composable BoxScope.() -> Unit) = Unit
@Composable fun RecoverFlow(email: String, onClose: () -> Unit) = Unit
@Composable fun EmailLinkFlow(link: String, onDone: () -> Unit) = LaunchedEffect(link) { onDone() }
@Composable fun CodeFlow(session: Session) = Unit
@Composable fun LockGate(content: @Composable () -> Unit) = content()
@Composable fun FirstSteps(onDone: () -> Unit) = LaunchedEffect(Unit) { onDone() }
@Composable fun ConfirmEmail(email: String, sendNow: Boolean = false, onOther: () -> Unit) = Unit
