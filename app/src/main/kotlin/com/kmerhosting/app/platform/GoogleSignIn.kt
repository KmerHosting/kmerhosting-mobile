package com.kmerhosting.app.platform

import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.kmerhosting.app.ui.platform.OutsideSignIn
import com.kmerhosting.shared.Config
import com.kmerhosting.shared.auth.Crypto
import kotlinx.coroutines.launch

/** Account window of the phone: the customer picks a Google account and types no password. */
class GoogleSignIn(private val activity: FragmentActivity, private val crypto: Crypto) {

    /** [OutsideSignIn.Failed] covers phones without Google services: the caller then opens the browser. */
    fun ask(onResult: (OutsideSignIn) -> Unit) {
        activity.lifecycleScope.launch { onResult(ask()) }
    }

    suspend fun ask(): OutsideSignIn {
        if (!Config.GOOGLE_WINDOW) return OutsideSignIn.Failed
        // Google signs the hash; the server compares it with the raw value, so a stolen token is useless.
        val nonce = crypto.random(32).hex()
        val option = GetSignInWithGoogleOption.Builder(Config.GOOGLE_WEB_CLIENT_ID)
            .setNonce(crypto.sha256(nonce.encodeToByteArray()).hex())
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential is CustomCredential) OutsideSignIn.GoogleToken(GoogleIdTokenCredential.createFrom(credential.data).idToken, nonce)
            else OutsideSignIn.Failed
        } catch (error: GetCredentialCancellationException) {
            // Google Play services report a refused application ("[16] ...") as a cancellation: that is a failure.
            if (error.errorMessage?.startsWith("[16]") == true) OutsideSignIn.Failed else OutsideSignIn.Cancelled
        } catch (_: GetCredentialException) {
            OutsideSignIn.Failed
        } catch (_: GoogleIdTokenParsingException) {
            OutsideSignIn.Failed
        }
    }

    private fun ByteArray.hex() = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
