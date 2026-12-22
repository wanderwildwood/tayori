package net.thunderbird.components.ui.bolt.theme.thunderbird

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import net.thunderbird.components.ui.bolt.theme.ThemeTypography

/**
 * The house scale (28 / 24 / 20 / 18 / 16) in the phone's own font, with 16sp as the floor: MMD's
 * 15 and 14 sp small styles are raised to 16 (Mudita's review, 4 Nov 2026), so a note line is at
 * least 24 px tall on the Kompakt, as in the shared houseTypography.
 *
 * Regular, not MMD's Medium: that is the weight these screens have always been drawn in, because
 * the bundled Lato they used before had no Medium.
 */
@Suppress("MagicNumber")
internal fun monochromeTypography(): ThemeTypography {
    fun style(size: Int, line: Int): TextStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = TextUnit.Unspecified,
    )
    return ThemeTypography(
        displayLarge = style(40, 48),
        displayMedium = style(34, 42),
        displaySmall = style(30, 38),
        headlineLarge = style(28, 36),
        headlineMedium = style(26, 34),
        headlineSmall = style(24, 32),
        titleLarge = style(24, 30),
        titleMedium = style(20, 26),
        titleSmall = style(16, 22),
        bodyLarge = style(20, 26),
        bodyMedium = style(18, 24),
        bodySmall = style(16, 22),
        labelLarge = style(18, 24),
        labelMedium = style(16, 22),
        labelSmall = style(16, 22),
    )
}
