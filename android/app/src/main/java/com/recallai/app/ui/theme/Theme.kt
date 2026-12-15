package com.recallai.app.ui.theme

import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recallai.app.R

/**
 * Recall palette, "calm study": warm paper canvas, deep teal as the one primary colour, amber as the
 * single warm accent, sage for quiet tiles, ink for the few dark hero cards. Names are kept from the
 * first palette so every screen picks the new look up automatically.
 */
object RecallColors {
    val Background = Color(0xFFF5F3EC)
    val Card = Color(0xFFFFFFFF)
    /** Quiet fill for rows, inputs and unselected options. */
    val Secondary = Color(0xFFEEECE4)
    /** Amber accent (highlights, streaks, the "now" bar). */
    val Yellow = Color(0xFFE7A33E)
    val SoftYellow = Color(0xFFFAECD2)
    /** Mid teal: progress fills, charts. */
    val Green = Color(0xFF2E8B7A)
    /** Deep teal: the primary colour (buttons, selected states, hero cards). */
    val DeepGreen = Color(0xFF1F5C55)
    /** Sage: soft tiles and selected backgrounds. */
    val SoftGreen = Color(0xFFDDEAE4)
    val Text = Color(0xFF1B1E1D)
    val TextSecondary = Color(0xFF5E6662)
    val Border = Color(0xFFE5E2D8)
    /** Lip under the primary button. */
    val BorderDark = Color(0xFFD3CFC2)

    val GreenText = Color(0xFF1F5C55)
    val YellowText = Color(0xFF8B5A10)
    val Coral = Color(0xFFD9826B)
    val SoftCoral = Color(0xFFF6E0D8)
    val CoralText = Color(0xFF9A4532)
    val Shadow = Color(0x1A2B3A35)

    /** Dark hero cards (streak) and icon chips. */
    val Ink = Color(0xFF22302C)
    /** Warm orange stat tile. */
    val Orange = Color(0xFFD9823A)
}

val Fraunces = FontFamily(
    Font(R.font.fraunces_medium, FontWeight.Medium),
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
)

val Nunito = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

private val typography = Typography(
    // Deliberately modest title sizes: no oversized headings.
    // Large serif titles (like the reference designs), sans everywhere else.
    headlineLarge = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.3).sp, color = RecallColors.Text),
    headlineMedium = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.3.sp),
)

private val colorScheme = lightColorScheme(
    primary = RecallColors.DeepGreen,
    onPrimary = Color.White,
    primaryContainer = RecallColors.SoftGreen,
    onPrimaryContainer = RecallColors.GreenText,
    secondary = RecallColors.Yellow,
    onSecondary = RecallColors.Text,
    secondaryContainer = RecallColors.SoftYellow,
    onSecondaryContainer = RecallColors.YellowText,
    tertiary = RecallColors.Coral,
    background = RecallColors.Background,
    onBackground = RecallColors.Text,
    surface = RecallColors.Card,
    onSurface = RecallColors.Text,
    surfaceVariant = RecallColors.Secondary,
    onSurfaceVariant = RecallColors.TextSecondary,
    outline = RecallColors.Border,
    outlineVariant = RecallColors.Border,
    error = RecallColors.CoralText,
    errorContainer = RecallColors.SoftCoral,
)

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Motion and feedback preferences, available everywhere. */
data class RecallPrefs(val reducedMotion: Boolean, val haptics: Boolean)

val LocalRecallPrefs = staticCompositionLocalOf { RecallPrefs(reducedMotion = false, haptics = true) }

@Composable
fun RecallTheme(reducedMotionSetting: Boolean, haptics: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Respect the system "remove animations" setting as well as the in-app toggle.
    val systemScale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    val prefs = RecallPrefs(reducedMotion = reducedMotionSetting || systemScale == 0f, haptics = haptics)
    CompositionLocalProvider(LocalRecallPrefs provides prefs) {
        MaterialTheme(colorScheme = colorScheme, typography = typography, shapes = shapes, content = content)
    }
}
