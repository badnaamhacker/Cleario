package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val SophisticatedColorScheme = darkColorScheme(
    primary = SophisticatedAccent,
    onPrimary = SophisticatedOnAccent,
    secondary = SophisticatedAccent,
    onSecondary = SophisticatedOnAccent,
    tertiary = AccentMutedBlue,
    background = SophisticatedBg,
    onBackground = SophisticatedText,
    surface = SophisticatedCardStart,
    onSurface = SophisticatedText,
    surfaceVariant = SophisticatedItemBg,
    onSurfaceVariant = SophisticatedText,
    error = ErrorRose
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Force dark theme by default as it is Sophisticated Dark
    dynamicColor: Boolean = false, // Set to false to preserve the precise Sophisticated Dark aesthetic
    content: @Composable () -> Unit,
) {
    val colorScheme = SophisticatedColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
