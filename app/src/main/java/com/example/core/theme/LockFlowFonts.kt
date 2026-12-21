package com.example.core.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.core.model.ClockStyleId

object LockFlowFonts {
    val Inter = FontFamily(
        Font(R.font.inter, FontWeight.Normal),
        Font(R.font.inter, FontWeight.Medium),
        Font(R.font.inter, FontWeight.SemiBold),
        Font(R.font.inter, FontWeight.Bold),
        Font(R.font.inter, FontWeight.ExtraBold),
        Font(R.font.inter, FontWeight.Light),
        Font(R.font.inter, FontWeight.Thin)
    )

    val Outfit = FontFamily(
        Font(R.font.outfit, FontWeight.Light),
        Font(R.font.outfit, FontWeight.Normal),
        Font(R.font.outfit, FontWeight.Medium),
        Font(R.font.outfit, FontWeight.SemiBold),
        Font(R.font.outfit, FontWeight.Bold),
        Font(R.font.outfit, FontWeight.ExtraBold)
    )

    val PlusJakartaSans = FontFamily(
        Font(R.font.plus_jakarta_sans, FontWeight.Thin),
        Font(R.font.plus_jakarta_sans, FontWeight.ExtraLight),
        Font(R.font.plus_jakarta_sans, FontWeight.Light),
        Font(R.font.plus_jakarta_sans, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans, FontWeight.Medium),
        Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
        Font(R.font.plus_jakarta_sans, FontWeight.Bold)
    )

    val PlayfairDisplay = FontFamily(
        Font(R.font.playfair_display, FontWeight.Normal),
        Font(R.font.playfair_display, FontWeight.Medium),
        Font(R.font.playfair_display, FontWeight.SemiBold),
        Font(R.font.playfair_display, FontWeight.Bold),
        Font(R.font.playfair_display, FontWeight.ExtraBold)
    )

    val Oswald = FontFamily(
        Font(R.font.oswald, FontWeight.Light),
        Font(R.font.oswald, FontWeight.Normal),
        Font(R.font.oswald, FontWeight.Medium),
        Font(R.font.oswald, FontWeight.SemiBold),
        Font(R.font.oswald, FontWeight.Bold)
    )

    val SpaceGrotesk = FontFamily(
        Font(R.font.space_grotesk, FontWeight.Light),
        Font(R.font.space_grotesk, FontWeight.Normal),
        Font(R.font.space_grotesk, FontWeight.Medium),
        Font(R.font.space_grotesk, FontWeight.SemiBold),
        Font(R.font.space_grotesk, FontWeight.Bold)
    )

    val InstrumentSerif = FontFamily(
        Font(R.font.instrument_serif, FontWeight.Normal)
    )

    fun forClockStyle(style: ClockStyleId): FontFamily = when (style) {
        ClockStyleId.BOLD_SANS -> Inter
        ClockStyleId.ROUNDED -> Outfit
        ClockStyleId.THIN -> PlusJakartaSans
        ClockStyleId.SERIF_DISPLAY -> PlayfairDisplay
        ClockStyleId.CONDENSED -> Oswald
        ClockStyleId.OUTLINED -> SpaceGrotesk
        ClockStyleId.GRADIENT -> Outfit
        ClockStyleId.BLOCKY_VERTICAL -> SpaceGrotesk
        ClockStyleId.EDITORIAL_ITALIC -> InstrumentSerif
    }
}
