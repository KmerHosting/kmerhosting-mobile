package com.kmerhosting.app.ui.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.kmerhosting.app.ui.LocalKmer
import com.kmerhosting.app.ui.LocalToasts
import com.kmerhosting.app.ui.components.Empty
import com.kmerhosting.app.ui.components.Kind
import com.kmerhosting.app.ui.components.Mood
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalPlatform
import com.kmerhosting.shared.account.Profile
import com.kmerhosting.shared.account.ProfileApi
import com.kmerhosting.shared.account.ProfileForm
import com.kmerhosting.shared.net.ApiError
import kotlinx.coroutines.launch

@Composable
internal fun ProfilePage() {
    val kmer = LocalKmer.current
    val platform = LocalPlatform.current
    val toasts = LocalToasts.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val gate = rememberGate()
    val own = ownProfile()
    val profile = own.value ?: Profile()
    // Null until something is typed, so a refresh in the background still updates the fields.
    var typed by remember { mutableStateOf<ProfileForm?>(null) }
    var refused by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    if (own.value == null && own.failed) return Failed(t("Profile"), own.retry)

    val form = typed ?: ProfileForm.of(profile)
    val changes = form.changes(profile)

    fun save() = gate.run {
        saving = true
        scope.launch {
            try {
                val saved = kmer.account.updateProfile(changes)
                own.save(saved)
                // The answer is the truth: a field the server did not take stays typed, and is said.
                val left = form.changes(saved)
                typed = if (left.isEmpty()) null else form
                if (left.isEmpty()) toasts.show(Mood.Ok, t("Profile saved.")) else toasts.show(Mood.Error, t("Something went wrong"))
            } catch (error: ApiError) {
                toasts.show(Mood.Error, failure(error))
            } finally {
                saving = false
            }
        }
    }

    fun picture(send: suspend ProfileApi.() -> String?) = gate.run {
        toasts.show(Mood.Busy, t("Saving…"))
        // Not tied to the page: the message on the screen must end even when the customer leaves.
        background.launch {
            try {
                val url = ProfileApi(kmer.backend).send()
                own.save((kmer.store.state.value.data?.summary?.profile?.takeIf { kmer.store.state.value.open == null } ?: profile).copy(profilePhotoUrl = url))
                toasts.show(Mood.Ok, t("Profile saved."))
            } catch (error: ApiError) {
                toasts.show(Mood.Error, failure(error))
            }
        }
    }

    fun pick(camera: Boolean) {
        picking = false
        platform.pickPhoto(camera) { file -> if (file != null) picture { setPhoto(file.type, file.bytes) } }
    }

    ProfileScreen(
        ProfileView(
            form, profile.fullName, profile.email.ifBlank { kmer.sessions.session?.email.orEmpty() }, profile.profilePhotoUrl,
            codeError = refused || form.foreignCode(profile.country),
            canSave = changes.isNotEmpty() && form.name.isNotBlank(), saving = saving, ready = own.value != null,
        ),
        onChange = {
            if (!saving) {
                if (it.code != form.code) refused = false
                typed = it
            }
        },
        onPicture = { picking = true },
        onSave = {
            focus.clearFocus()
            if (form.unknownCode) refused = true else save()
        },
    ) {
        if (picking) PictureSheet(
            removable = profile.profilePhotoUrl != null,
            onCamera = { pick(true) }, onGallery = { pick(false) },
            onRemove = { picking = false; picture { removePhoto() } },
        ) { picking = false }
        OfflineWindow(gate)
    }
}

/** The page has nothing to show: the server failed, or there is no network. */
@Composable
internal fun Failed(title: String, onRetry: () -> Unit) = Page(top = { TopBar(title) }, tab = Tab.Account) {
    Empty(Carbon.WarningAlt, t("Something went wrong"), t("The page could not be displayed. Try again in a moment."), Modifier.weight(1f), t("Try again"), Kind.Primary, onRetry)
}
