package com.kmerhosting.app.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

private val centered = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Same boxes as the approved screens: [size] and [line] in sp, text centered in its line. */
@Composable
fun textStyle(
    size: Number = 14,
    line: Number = 20,
    weight: Int = 400,
    color: Color = kh.t1,
    align: TextAlign = TextAlign.Start,
    mono: Boolean = false,
): TextStyle = TextStyle(
    color = color,
    fontSize = size.toFloat().sp,
    lineHeight = line.toFloat().sp,
    fontWeight = FontWeight(weight),
    fontFamily = if (mono) LocalFonts.current.mono else LocalFonts.current.sans,
    textAlign = align,
    textDirection = if (mono) TextDirection.Ltr else TextDirection.Content,
    lineHeightStyle = centered,
)

@Composable
fun Txt(
    text: String,
    modifier: Modifier = Modifier,
    size: Number = 14,
    line: Number = 20,
    weight: Int = 400,
    color: Color = kh.t1,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
    mono: Boolean = false,
) = BasicText(text, modifier, textStyle(size, line, weight, color, align, mono), maxLines = maxLines, overflow = TextOverflow.Ellipsis, softWrap = true)

@Composable
fun Txt(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    size: Number = 14,
    line: Number = 20,
    weight: Int = 400,
    color: Color = kh.t1,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(text, modifier, textStyle(size, line, weight, color, align), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

// The text roles used again and again. Anything else takes Txt with its own numbers.
/** Page heading, 22/28. */
@Composable fun H1(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) = Txt(text, modifier, 22, 28, 600, align = align)

/** Section heading, 16/22. */
@Composable fun H2(text: String, modifier: Modifier = Modifier) = Txt(text, modifier, 16, 22, 600)

/** Secondary sentence, 14/20. */
@Composable fun Sub(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) = Txt(text, modifier, 14, 20, color = kh.t2, align = align)

/** Small sentence, 13/18. */
@Composable fun Small(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) = Txt(text, modifier, 13, 18, color = kh.t2, align = align)

/** Label of a value, 12/16. */
@Composable fun Label(text: String, modifier: Modifier = Modifier) = Txt(text, modifier, 12, 16, color = kh.t2)
