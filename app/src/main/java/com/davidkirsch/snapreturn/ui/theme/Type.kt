package com.davidkirsch.snapreturn.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.R

// Bundled directly under res/font/ (not the Google Fonts downloadable-font
// provider) so text renders correctly from the very first frame on install,
// with no dependency on a Play Services font-cache fetch completing first.
// These are the exact same Poppins files already used on the marketing site
// (snapreturn-backend/public/assets/fonts/), just converted from .woff2 to
// .ttf -- so the app and the website finally share one real typeface instead
// of the app silently falling back to whatever system font the OEM ships.
val PoppinsFontFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_bold, FontWeight.Bold)
)

// Poppins renders visually larger than Roboto (Material3's default font) at
// the same declared sp size -- its geometric letterforms have a taller
// x-height/cap-height, so text felt noticeably oversized app-wide once it
// replaced the system font everywhere. Rather than eyeballing new sizes for
// all fifteen styles, every size/lineHeight/letterSpacing is scaled down by
// this one factor, preserving Material3's proportions (and each style's
// size relative to the others) while bringing the *visual* size back in
// line with what users were used to.
private const val POPPINS_SCALE = 0.8f

private val defaultTypeScale = Typography()

private fun TextStyle.toPoppins(weight: FontWeight? = null): TextStyle = copy(
    fontFamily = PoppinsFontFamily,
    fontWeight = weight ?: fontWeight,
    fontSize = fontSize * POPPINS_SCALE,
    lineHeight = lineHeight * POPPINS_SCALE,
    letterSpacing = letterSpacing * POPPINS_SCALE
)

val Typography = Typography(
    displayLarge = defaultTypeScale.displayLarge.toPoppins(),
    displayMedium = defaultTypeScale.displayMedium.toPoppins(),
    displaySmall = defaultTypeScale.displaySmall.toPoppins(),
    headlineLarge = defaultTypeScale.headlineLarge.toPoppins(),
    headlineMedium = defaultTypeScale.headlineMedium.toPoppins(),
    headlineSmall = defaultTypeScale.headlineSmall.toPoppins(),
    // Screen titles ("Tracking", "Wishlist", "Warranty Passport", ...) get the
    // Bold weight rather than Material3's default -- a deliberate branding
    // choice so screen headers read with real presence instead of matching
    // the weight of an ordinary title.
    titleLarge = defaultTypeScale.titleLarge.toPoppins(FontWeight.Bold),
    titleMedium = defaultTypeScale.titleMedium.toPoppins(FontWeight.Medium),
    titleSmall = defaultTypeScale.titleSmall.toPoppins(FontWeight.Medium),
    bodyLarge = defaultTypeScale.bodyLarge.toPoppins(),
    bodyMedium = defaultTypeScale.bodyMedium.toPoppins(),
    bodySmall = defaultTypeScale.bodySmall.toPoppins(),
    labelLarge = defaultTypeScale.labelLarge.toPoppins(FontWeight.Medium),
    labelMedium = defaultTypeScale.labelMedium.toPoppins(FontWeight.Medium),
    labelSmall = defaultTypeScale.labelSmall.toPoppins(FontWeight.Medium)
)
