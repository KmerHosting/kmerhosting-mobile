package com.kmerhosting.app.platform

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.kmerhosting.app.ui.platform.UnlockResult

// Android 9 and 10 refuse a strong biometric together with the phone PIN.
private val biometric = if (Build.VERSION.SDK_INT in 28..29) BIOMETRIC_WEAK else BIOMETRIC_STRONG

/** A fingerprint or a face is registered on the phone. */
fun unlockAvailable(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(biometric) == BiometricManager.BIOMETRIC_SUCCESS

/** The phone's own window: fingerprint or face, or the phone PIN. Always answers once. */
fun unlock(activity: FragmentActivity, title: String, subtitle: String, onResult: (UnlockResult) -> Unit) {
    // Android would ignore the request without a word.
    if (activity.isFinishing || activity.supportFragmentManager.isStateSaved) return onResult(UnlockResult.Cancelled)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        private var refused = false

        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(UnlockResult.Unlocked)

        /** One bad reading: the window stays open and says so itself. */
        override fun onAuthenticationFailed() {
            refused = true
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            val left = errorCode in setOf(
                BiometricPrompt.ERROR_USER_CANCELED, BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_CANCELED,
                BiometricPrompt.ERROR_NO_BIOMETRICS, BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                BiometricPrompt.ERROR_HW_NOT_PRESENT, BiometricPrompt.ERROR_HW_UNAVAILABLE,
            )
            onResult(if (left && !refused) UnlockResult.Cancelled else UnlockResult.Failed)
        }
    }
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle.ifBlank { null })
        .setAllowedAuthenticators(biometric or DEVICE_CREDENTIAL)
        .setConfirmationRequired(false)
        .build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
}
