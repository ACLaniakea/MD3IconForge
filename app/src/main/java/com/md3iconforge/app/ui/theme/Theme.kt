package com.md3iconforge.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.md3iconforge.app.data.AppColorStyle
import com.md3iconforge.app.data.AppThemeMode

private val BlueLightScheme = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF00639B),
    secondaryContainer = Color(0xFFC2E7FF),
    onSecondaryContainer = Color(0xFF001D35)
)

private val BlueDarkScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF7FCFFF),
    secondaryContainer = Color(0xFF004A77),
    onSecondaryContainer = Color(0xFFC2E7FF)
)

private val GreenLightScheme = lightColorScheme(
    primary = Color(0xFF146C2E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC4EED0),
    onPrimaryContainer = Color(0xFF072711),
    secondary = Color(0xFF4F6354),
    secondaryContainer = Color(0xFFD2E8D5),
    onSecondaryContainer = Color(0xFF0D1F13)
)

private val GreenDarkScheme = darkColorScheme(
    primary = Color(0xFF6DD58C),
    onPrimary = Color(0xFF0A3818),
    primaryContainer = Color(0xFF0F5223),
    onPrimaryContainer = Color(0xFFC4EED0),
    secondary = Color(0xFFB6CCB9),
    secondaryContainer = Color(0xFF384B3D),
    onSecondaryContainer = Color(0xFFD2E8D5)
)

private val PurpleLightScheme = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF625B71),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1D192B)
)

private val PurpleDarkScheme = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCCC2DC),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8)
)

private val OrangeLightScheme = lightColorScheme(
    primary = Color(0xFFB25E00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCC2),
    onPrimaryContainer = Color(0xFF381B00),
    secondary = Color(0xFF755846),
    secondaryContainer = Color(0xFFFFDBC7),
    onSecondaryContainer = Color(0xFF2B1609)
)

private val OrangeDarkScheme = darkColorScheme(
    primary = Color(0xFFFFB77C),
    onPrimary = Color(0xFF5A2C00),
    primaryContainer = Color(0xFF834200),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFE4BFA9),
    secondaryContainer = Color(0xFF5B4130),
    onSecondaryContainer = Color(0xFFFFDBC7)
)

private val MonochromeLightScheme = lightColorScheme(
    primary = Color(0xFF1F1F1F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E3E3),
    onPrimaryContainer = Color(0xFF141414),
    secondary = Color(0xFF5E5E5E),
    secondaryContainer = Color(0xFFEDEDED),
    onSecondaryContainer = Color(0xFF1C1C1C)
)

private val MonochromeDarkScheme = darkColorScheme(
    primary = Color(0xFFE3E3E3),
    onPrimary = Color(0xFF1A1A1A),
    primaryContainer = Color(0xFF343434),
    onPrimaryContainer = Color(0xFFF2F2F2),
    secondary = Color(0xFFC4C7C5),
    secondaryContainer = Color(0xFF2B2B2B),
    onSecondaryContainer = Color(0xFFE3E3E3)
)

@Composable
fun MD3IconForgeTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    colorStyle: AppColorStyle = AppColorStyle.DYNAMIC,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colorScheme: ColorScheme = when (colorStyle) {
        AppColorStyle.DYNAMIC -> runCatching {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }.getOrElse {
            if (darkTheme) BlueDarkScheme else BlueLightScheme
        }
        AppColorStyle.BLUE -> if (darkTheme) BlueDarkScheme else BlueLightScheme
        AppColorStyle.GREEN -> if (darkTheme) GreenDarkScheme else GreenLightScheme
        AppColorStyle.PURPLE -> if (darkTheme) PurpleDarkScheme else PurpleLightScheme
        AppColorStyle.ORANGE -> if (darkTheme) OrangeDarkScheme else OrangeLightScheme
        AppColorStyle.MONOCHROME -> if (darkTheme) MonochromeDarkScheme else MonochromeLightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
