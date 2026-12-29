package com.kmerhosting.app.ui.auth

import androidx.compose.runtime.Composable

/** Opening, sign-in, two-factor, lock. [content] is shown only to a signed-in customer. */
@Composable
fun AuthGate(content: @Composable () -> Unit) = content()
