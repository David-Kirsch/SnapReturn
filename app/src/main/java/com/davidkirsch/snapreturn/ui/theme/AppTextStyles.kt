package com.davidkirsch.snapreturn.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * App-wide text style tokens, replacing the hardcoded per-screen fontSize/fontWeight literals
 * that had drifted out of sync across the app. Every Text() call site should use one of these
 * four via `style = AppTextStyles.X` rather than its own fontSize/fontWeight values, so a future
 * size tweak is a one-line change here instead of another app-wide sweep.
 *
 * These four are deliberately flat: three of the five original categories (buttons, in-page
 * titles, and labels) all render identically at Bold 13sp, so [TitleLabel] covers all three.
 * [ScreenHeader] is the one exception carved out above that flat scale -- a full-screen or
 * bottom-sheet/dialog's own top-level heading ("Settings", "Wishlist", "Unlock SnapReturn Pro")
 * stays visibly larger so users can still tell "this is the top of the screen" at a glance,
 * while everything below it -- card titles, dialog CTAs, labels, body copy, fine print --
 * follows the flat scale.
 *
 * Sizes are literal target sizes, not run through Type.kt's POPPINS_SCALE -- that scale exists
 * to correct Material3's *default* type scale for Poppins' larger x-height, but these four
 * values were chosen directly as the actual on-screen sizes, so applying POPPINS_SCALE on top
 * would shrink them again by mistake.
 */
object AppTextStyles {
    /** A screen's or bottom sheet/dialog's own top-level heading. Not for in-page card/section
     * titles -- those are [TitleLabel]. */
    val ScreenHeader = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp
    )

    /** Buttons, in-page card/section titles, dialog titles that aren't the screen's own top-level
     * header, and labels (chips, badges, form field labels, tab labels). */
    val TitleLabel = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp
    )

    /** Primary descriptive/informational text -- paragraph copy, list item descriptions. */
    val Body = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp
    )

    /** Subtitles directly under a title, helper/hint text, disclaimers, fine print, timestamps,
     * and other small muted secondary text. */
    val Caption = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp
    )
}
