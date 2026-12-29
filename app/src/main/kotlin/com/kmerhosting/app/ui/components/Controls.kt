package com.kmerhosting.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kmerhosting.app.ui.i18n.t
import com.kmerhosting.app.ui.icons.Carbon
import com.kmerhosting.app.ui.theme.Txt
import com.kmerhosting.app.ui.theme.kh
import com.kmerhosting.app.ui.theme.textStyle

/** Fill, border and text of a button. */
enum class Kind { Primary, Outline, Danger, DangerOutline, Tertiary }

/** [busy]: the waiting circle replaces the icon and the button cannot be touched twice. */
@Composable
fun KhButton(
    text: String, modifier: Modifier = Modifier, kind: Kind = Kind.Primary, icon: ImageVector? = null,
    enabled: Boolean = true, busy: Boolean = false, height: Dp = 48.dp, radius: Dp = 12.dp, textSize: Number = 15, onClick: () -> Unit,
) {
    val fill = when (kind) { Kind.Primary -> kh.brand; Kind.Danger -> kh.danger; else -> Color.Transparent }
    val line = when (kind) { Kind.Outline -> kh.field; Kind.DangerOutline -> kh.err; Kind.Tertiary -> kh.link; else -> Color.Transparent }
    val color = when (kind) { Kind.Primary, Kind.Danger -> Color.White; Kind.Outline -> kh.t1; Kind.DangerOutline -> kh.errText; Kind.Tertiary -> kh.link }
    val shape = RoundedCornerShape(radius)
    Row(
        modifier.alpha(if (enabled) 1f else .45f).heightIn(min = height).clip(shape).background(fill).border(1.dp, line, shape)
            .tap(enabled && !busy, shape, onClick = onClick).padding(horizontal = if (height < 48.dp) 9.dp else 17.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (busy) Spinner(18.dp, color) else if (icon != null) Icon(icon, 18.dp, color)
        Txt(text, size = textSize, line = textSize.toFloat() * 1.4f, weight = 500, color = color, align = TextAlign.Center, maxLines = 2)
    }
}

/** "Continue with Google": colors asked by Google, same shape for GitHub. */
@Composable
fun SocialButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit, logo: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.fillMaxWidth().alpha(if (enabled) 1f else .45f).heightIn(min = 48.dp).clip(shape).background(kh.socialFill).border(1.dp, kh.socialLine, shape)
            .tap(enabled, shape, onClick = onClick).padding(horizontal = 17.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        logo()
        Txt(text, size = 15, line = 21, weight = 500, color = kh.socialText, maxLines = 1)
    }
}

/** Blue text to touch. The touch area is larger than the text. */
@Composable
fun Link(text: String, modifier: Modifier = Modifier, size: Number = 14, line: Number = 20, color: Color = kh.link, align: TextAlign = TextAlign.Start, enabled: Boolean = true, onClick: () -> Unit) =
    Txt(text, modifier.alpha(if (enabled) 1f else .45f).touchArea(enabled, onClick), size, line, 500, color, align)

/** Adds 12 dp of touch around a small text without moving anything. */
private fun Modifier.touchArea(enabled: Boolean, onClick: () -> Unit) = this.tap(enabled, RoundedCornerShape(4.dp), onClick = onClick)

/** What the keyboard proposes in a field. */
enum class Entry { Text, Name, Email, Password, NewPassword, Number, Phone, Search, Code, Url }

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    entry: Entry = Entry.Text,
    help: String? = null,
    /** Shown under the field, in red. An empty text only colors the border. */
    error: String? = null,
    enabled: Boolean = true,
    mono: Boolean = false,
    /** More than 1 makes a text area of at least [areaHeight]. */
    lines: Int = 1,
    areaHeight: Dp = 120.dp,
    prefix: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    action: ImeAction = ImeAction.Default,
    onAction: () -> Unit = {},
    /** Workbench only: draws the field as if it had the cursor. */
    focused: Boolean = false,
    background: Color = kh.bg,
) {
    val source = remember { MutableInteractionSource() }
    val hasFocus by source.collectIsFocusedAsState()
    val focus = hasFocus || focused
    val secret = entry == Entry.Password || entry == Entry.NewPassword
    var visible by remember { mutableStateOf(false) }
    val border = when { error != null -> kh.err; focus -> kh.link; else -> kh.field }
    val shape = RoundedCornerShape(12.dp)
    val area = lines > 1
    // Phone numbers and technical values read from left to right, and still start on the side of the language.
    val leftToRight = mono || entry == Entry.Phone
    val side = if (leftToRight && LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.End else TextAlign.Start
    val style = textStyle(if (mono) 13 else 15, if (area) 22 else 21, color = kh.t1, align = side, mono = mono)
        .let { if (leftToRight) it.copy(textDirection = TextDirection.Ltr) else it }
        .let { if (secret && !visible) it.copy(letterSpacing = 3.sp) else it }
    Column(modifier.fillMaxWidth()) {
        if (label != null) {
            Txt(label, size = 13, line = 18, color = kh.t2)
            Spacer(Modifier.height(6.dp))
        }
        BasicTextField(
            value, { if (!area) onChange(it.replace("\n", "")) else onChange(it) },
            Modifier.fillMaxWidth().alpha(if (enabled) 1f else .45f).semantics { if (label != null || placeholder.isNotEmpty()) contentDescription = label ?: placeholder },
            enabled = enabled, textStyle = style, singleLine = !area, maxLines = if (area) Int.MAX_VALUE else 1,
            cursorBrush = SolidColor(kh.link), interactionSource = source,
            visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                capitalization = when (entry) { Entry.Name -> KeyboardCapitalization.Words; Entry.Text -> KeyboardCapitalization.Sentences; else -> KeyboardCapitalization.None },
                autoCorrect = entry == Entry.Text && !mono,
                keyboardType = when (entry) {
                    Entry.Email -> KeyboardType.Email
                    Entry.Password, Entry.NewPassword -> KeyboardType.Password
                    Entry.Number -> KeyboardType.Number
                    Entry.Code -> KeyboardType.NumberPassword
                    Entry.Phone -> KeyboardType.Phone
                    Entry.Url -> KeyboardType.Uri
                    else -> KeyboardType.Text
                },
                imeAction = action,
            ),
            keyboardActions = KeyboardActions { onAction() },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (area) Modifier.heightIn(min = areaHeight) else Modifier.heightIn(min = 48.dp))
                        .clip(shape).background(background)
                        .border(if (focus || error != null) 2.dp else 1.dp, border, shape)
                        .padding(horizontal = 15.dp, vertical = if (area) 13.dp else 0.dp),
                    Arrangement.spacedBy(10.dp), if (area) Alignment.Top else Alignment.CenterVertically,
                ) {
                    prefix?.invoke()
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Txt(placeholder, size = if (mono) 13 else 15, line = if (area) 22 else 21, color = kh.t3, maxLines = if (area) 4 else 1, mono = mono)
                        inner()
                    }
                    suffix?.invoke()
                    if (secret) {
                        Box(Modifier.size(20.dp).tap(enabled, CircleShape) { visible = !visible }) {
                            Icon(if (visible) Carbon.ViewOff else Carbon.View, 20.dp, kh.t2, label = t(if (visible) "Hide password" else "Show password"))
                        }
                    }
                }
            },
        )
        if (!error.isNullOrBlank()) FieldError(error) else if (help != null) {
            Spacer(Modifier.height(6.dp))
            Txt(help, size = 12, line = 16, color = kh.t2)
        }
    }
}

/** Red sentence with its sign, under a field. */
@Composable
fun FieldError(text: String, modifier: Modifier = Modifier.padding(top = 6.dp)) = Row(modifier, Arrangement.spacedBy(6.dp)) {
    Icon(Carbon.WarningFilled, 16.dp, kh.errText)
    Txt(text, size = 12, line = 16, color = kh.errText)
}

/** Looks like a field, opens a list. */
@Composable
fun Picker(value: String, modifier: Modifier = Modifier, label: String? = null, placeholder: String = "", error: String? = null, help: String? = null, prefix: (@Composable () -> Unit)? = null, background: Color = kh.bg, onClick: () -> Unit) = Column(modifier.fillMaxWidth()) {
    if (label != null) {
        Txt(label, size = 13, line = 18, color = kh.t2)
        Spacer(Modifier.height(6.dp))
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(background).border(if (error != null) 2.dp else 1.dp, if (error != null) kh.err else kh.field, shape)
            .tap(shape = shape, role = Role.DropdownList, onClick = onClick).padding(horizontal = 15.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        prefix?.invoke()
        Txt(value.ifEmpty { placeholder }, Modifier.weight(1f), 15, 21, color = if (value.isEmpty()) kh.t3 else kh.t1, maxLines = 1)
        Icon(Carbon.ChevronDown, 20.dp, kh.t2)
    }
    if (!error.isNullOrBlank()) FieldError(error) else if (help != null) {
        Spacer(Modifier.height(6.dp))
        Txt(help, size = 12, line = 16, color = kh.t2)
    }
}

@Composable
fun SearchField(value: String, placeholder: String, modifier: Modifier = Modifier, focused: Boolean = false, background: Color = kh.bg, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Field(
        value, onChange, modifier, placeholder = placeholder, entry = Entry.Search, focused = focused, background = background,
        // The results are already there: the key only closes the keyboard.
        action = ImeAction.Search, onAction = { focus.clearFocus() },
        prefix = { Icon(Carbon.Search, 20.dp, kh.t2) },
        suffix = if (value.isEmpty()) null else ({ Box(Modifier.size(20.dp).tap(shape = CircleShape) { onChange("") }) { Icon(Carbon.Close, 20.dp, kh.t2, label = t("Clear search")) } }),
    )
}

/** On or off, at once. */
@Composable
fun Switch(on: Boolean, label: String, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val fill by animateColorAsState(if (on) kh.brand else kh.off, tween(150))
    val start by animateDpAsState(if (on) 21.dp else 3.dp, tween(150))
    Box(
        Modifier.size(44.dp, 26.dp).alpha(if (enabled) 1f else .45f).clip(RoundedCornerShape(13.dp)).background(fill)
            .toggleable(on, remember { MutableInteractionSource() }, null, enabled, Role.Switch, onChange).semantics { contentDescription = label },
    ) { Box(Modifier.offset(start, 3.dp).size(20.dp).background(Color.White, CircleShape)) }
}

@Composable
fun CheckMark(on: Boolean, size: Dp = 20.dp) {
    val shape = RoundedCornerShape(5.dp)
    Box(Modifier.size(size).clip(shape).then(if (on) Modifier.background(kh.brand) else Modifier.border(1.5.dp, kh.t2, shape)), Alignment.Center) {
        if (on) Icon(Carbon.Checkmark, 16.dp, Color.White)
    }
}

/** Box to tick with its sentence, all of it to touch. */
@Composable
fun CheckRow(text: String, on: Boolean, modifier: Modifier = Modifier, small: Boolean = false, onChange: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().toggleable(on, remember { MutableInteractionSource() }, null, true, Role.Checkbox, onChange),
    Arrangement.spacedBy(10.dp),
) {
    CheckMark(on)
    Txt(text, Modifier.weight(1f), if (small) 13 else 14, 20, color = if (small) kh.t2 else kh.t1)
}

@Composable
fun RadioMark(on: Boolean) = Box(Modifier.size(20.dp).border(if (on) 6.dp else 1.5.dp, if (on) kh.link else kh.t2, CircleShape))

/** Two buttons of the same width. */
@Composable
fun ButtonPair(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), content = content)
