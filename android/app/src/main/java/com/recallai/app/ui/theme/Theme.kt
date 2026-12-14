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

/** The Recall palette: warm off-whites with muted yellow and green. No neon, no dark-purple AI look. */
object RecallColors {
    val Background = Color(0xFFFFFDF7)
    val Card = Color(0xFFFFFFFF)
    val Secondary = Color(0xFFF8FAF7)
    val Yellow = Color(0xFFE9C85B)
    val SoftYellow = Color(0xFFF8EDBF)
    val Green = Color(0xFF7BBF6A)
    val DeepGreen = Color(0xFF5FA250)
    val SoftGreen = Color(0xFFDDEFD7)
    val Text = Color(0xFF1F1F1F)
    val TextSecondary = Color(0xFF5F665F)
    val Border = Color(0xFFE8E5D9)
    /** 3D edge under tappable neutral elements. */
    val BorderDark = Color(0xFFD9D4C3)

    // Supporting tones (derived, still muted). Deep green is used for text on light backgrounds
    // because #7BBF6A alone doesn't reach 4.5:1 contrast on white.
    val GreenText = Color(0xFF3F7A33)
    val YellowText = Color(0xFF7A5F12)
    val Coral = Color(0xFFD9826B)
    val SoftCoral = Color(0xFFF7E1DA)
    val CoralText = Color(0xFF9A4532)
    val Shadow = Color(0x1A5F665F)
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
    headlineLarge = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 31.sp, color = RecallColors.Text),
    headlineMedium = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    headlineSmall = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp),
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
    medium = RoundedCornerShape(18.dp),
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
