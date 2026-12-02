package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val AstraDarkColorScheme = darkColorScheme(
    primary = AstralCyan,
    onPrimary = VoidNavy,
    primaryContainer = AstralCyanTint,
    onPrimaryContainer = CrispMist,
    secondary = StarlightGold,
    onSecondary = VoidNavy,
    secondaryContainer = StarlightGoldTint,
    onSecondaryContainer = StarlightGold,
    tertiary = NebulaViolet,
    onTertiary = VoidNavy,
    tertiaryContainer = NebulaVioletTint,
    onTertiaryContainer = CrispMist,
    background = VoidNavy,
    onBackground = CrispMist,
    surface = DeepObservatory,
    onSurface = CrispMist,
    surfaceVariant = SlateIndigo,
    onSurfaceVariant = SoftSlateText,
    surfaceContainer = SlateIndigo,
    surfaceContainerHigh = ElevatedIndigo,
    outline = OutlineIndigo,
    error = CoralAlert,
    onError = VoidNavy,
    errorContainer = CoralAlertContainer,
    onErrorContainer = CrispMist
)

private val AstraLightColorScheme = lightColorScheme(
    primary = DeepCobalt,
    onPrimary = PureFrost,
    primaryContainer = DeepCobaltContainer,
    onPrimaryContainer = DeepSkyInk,
    secondary = SkyBlueAccent,
    onSecondary = PureFrost,
    secondaryContainer = SkyBlueContainer,
    onSecondaryContainer = DeepSkyInk,
    tertiary = SkyBlueAccent,
    onTertiary = PureFrost,
    tertiaryContainer = SkyBlueContainer,
    onTertiaryContainer = DeepSkyInk,
    background = AlabasterMist,
    onBackground = InkSlate,
    surface = PureFrost,
    onSurface = InkSlate,
    surfaceVariant = SoftCloud,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = PureFrost,
    surfaceContainerLow = IceBlueSurface,
    surfaceContainer = SoftCloud,
    surfaceContainerHigh = LightBlueElevated,
    outline = LightBorder,
    outlineVariant = LightBorderSubtle,
    error = LightError,
    onError = PureFrost,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightError
)

private val AstraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AstraAiTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> AstraDarkColorScheme
        else -> AstraLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AstraTypography,
        shapes = AstraShapes,
        content = content
    )
}
