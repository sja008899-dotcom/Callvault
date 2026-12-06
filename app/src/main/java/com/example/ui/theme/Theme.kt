package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val VaultDarkColorScheme = darkColorScheme(
    primary = VaultTeal400,
    onPrimary = VaultTeal950,
    primaryContainer = VaultTeal700,
    onPrimaryContainer = Color.White,
    secondary = VaultAmber400,
    onSecondary = VaultAmber950,
    secondaryContainer = VaultAmber950,
    onSecondaryContainer = VaultAmber400,
    tertiary = VaultEmerald500,
    onTertiary = VaultEmerald950,
    background = VaultMidnight,
    onBackground = VaultSlate200,
    surface = VaultSlate900,
    onSurface = VaultSlate200,
    surfaceVariant = VaultSlate800,
    onSurfaceVariant = VaultSlate400,
    outline = VaultSlate700,
    error = VaultRed400,
    onError = VaultRed950,
    errorContainer = VaultRed950,
    onErrorContainer = VaultRed400
)

private val VaultLightColorScheme = lightColorScheme(
    primary = VaultTeal700,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = VaultTeal950,
    secondary = VaultAmber500,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = VaultAmber950,
    tertiary = VaultEmerald500,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = Color(0xFFCBD5E1),
    error = VaultRed500,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = VaultRed950
)

@Composable
fun CallVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> VaultDarkColorScheme
        else -> VaultLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CallVaultTypography,
        content = content
    )
}
