package com.kmerhosting.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kmerhosting.app.ui.components.Avatar
import com.kmerhosting.app.ui.components.Entry
import com.kmerhosting.app.ui.components.Field
import com.kmerhosting.app.ui.components.FieldError
import com.kmerhosting.app.ui.components.Icon
import com.kmerhosting.app.ui.components.Item
import com.kmerhosting.app.ui.components.KhButton
import com.kmerhosting.app.ui.components.Link
import com.kmerhosting.app.ui.components.Page
import com.kmerhosting.app.ui.components.Sheet
import com.kmerhosting.app.ui.components.SheetRows
import com.kmerhosting.app.ui.components.TopBar
import com.kmerhosting.app.ui.components.initials
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.nav.Tab
import com.kmerhosting.app.ui.platform.LocalBars
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.shared.account.ProfileForm

data class ProfileView(
    val form: ProfileForm,
    /** Name already saved, for the initials: they do not change while typing. */
    val name: String,
    val email: String,
    val photo: String? = null,
    val codeError: Boolean = false,
    /** Something changed and may be saved. */
    val canSave: Boolean = false,
    val saving: Boolean = false,
    /** The profile is there: the fields may be edited. */
    val ready: Boolean = true,
)

@Composable
fun ProfileScreen(
    view: ProfileView,
    onChange: (ProfileForm) -> Unit = {},
    onPicture: () -> Unit = {},
    onSave: () -> Unit = {},
    /** Workbench only: the name has the cursor. */
    focused: Boolean = false,
    over: @Composable BoxScope.() -> Unit = {},
) = Page(
    top = { TopBar(t("Profile")) }, tab = Tab.Account, gap = 0.dp, over = over,
    padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
) {
    val bars = LocalBars.current
    val focus = LocalFocusManager.current
    val form = view.form
    // The keyboard takes half of the screen: only the fields stay.
    val typing = bars.keyboard > bars.bottom
    val next = { focus.moveFocus(FocusDirection.Next); Unit }
    if (!typing) Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Avatar(initials(view.name.ifBlank { view.email }), 72.dp, view.photo, 24)
        Link(t("Change picture"), enabled = view.ready, onClick = onPicture)
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Field(form.name, { onChange(form.copy(name = it)) }, label = t("Full name"), entry = Entry.Name, enabled = view.ready, action = ImeAction.Next, onAction = next, focused = focused)
        Field(
            view.email, {}, Modifier.focusProperties { canFocus = false }, label = t("Email address"),
            help = if (typing) null else t("Contact support to change it."), suffix = { Icon(Carbon.Locked, 20.dp, kh.t2) },
        )
        Field(form.company, { onChange(form.copy(company = it)) }, label = t("Company"), entry = Entry.Name, enabled = view.ready, action = ImeAction.Next, onAction = next)
        Column {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Field(form.code, { onChange(form.copy(code = ProfileForm.shownCode(it))) }, Modifier.width(104.dp), label = t("Code"), entry = Entry.Phone, enabled = view.ready, action = ImeAction.Next, onAction = next)
                Field(form.phone, { onChange(form.copy(phone = it)) }, Modifier.weight(1f), label = t("Phone number"), entry = Entry.Phone, enabled = view.ready, action = ImeAction.Done, onAction = { focus.clearFocus() })
            }
            if (view.codeError) FieldError(t("This calling code does not match your country."))
        }
        KhButton(t(if (view.saving) "Saving…" else "Save profile"), Modifier.fillMaxWidth(), enabled = view.canSave, busy = view.saving, onClick = onSave)
    }
}

/** Where the new picture comes from. [removable]: there is one to remove. */
@Composable
fun BoxScope.PictureSheet(removable: Boolean, onCamera: () -> Unit, onGallery: () -> Unit, onRemove: () -> Unit, onClose: () -> Unit) = Sheet(t("Profile picture"), onClose) {
    SheetRows(listOfNotNull("camera", "gallery", if (removable) "remove" else null)) { source ->
        when (source) {
            "camera" -> Item(t("Take a photo"), icon = Carbon.Camera, minHeight = 56.dp, inset = 0.dp, onClick = onCamera)
            "gallery" -> Item(t("Choose from gallery"), icon = Carbon.Image, minHeight = 56.dp, inset = 0.dp, onClick = onGallery)
            else -> Item(t("Remove picture"), icon = Carbon.TrashCan, iconColor = kh.errText, titleColor = kh.errText, minHeight = 56.dp, inset = 0.dp, onClick = onRemove)
        }
    }
}
