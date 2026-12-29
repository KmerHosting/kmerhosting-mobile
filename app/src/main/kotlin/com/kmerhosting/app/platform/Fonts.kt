package com.kmerhosting.app.platform

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.kmerhosting.app.R
import com.kmerhosting.app.ui.theme.KhFonts

/** Google Sans Flex and Roboto Mono. Other alphabets come from the fonts of the phone. */
fun fonts() = KhFonts(
    FontFamily(Font(R.font.google_sans_flex_regular, FontWeight(400)), Font(R.font.google_sans_flex_medium, FontWeight(500)), Font(R.font.google_sans_flex_semibold, FontWeight(600))),
    FontFamily(Font(R.font.roboto_mono_regular, FontWeight(400)), Font(R.font.roboto_mono_medium, FontWeight(500))),
)
