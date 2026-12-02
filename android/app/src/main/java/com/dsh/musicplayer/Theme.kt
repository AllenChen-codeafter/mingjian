package com.dsh.musicplayer

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val MingJianColors = darkColorScheme(
    primary = Color(0xFFC7F56F),
    onPrimary = Color(0xFF18210E),
    primaryContainer = Color(0xFF33451D),
    onPrimaryContainer = Color(0xFFE3FFB5),
    secondary = Color(0xFFB9A9FF),
    onSecondary = Color(0xFF241947),
    background = Color(0xFF0B0D12),
    onBackground = Color(0xFFF5F6F8),
    surface = Color(0xFF151820),
    onSurface = Color(0xFFF5F6F8),
    surfaceVariant = Color(0xFF1C202A),
    onSurfaceVariant = Color(0xFFAAB0BE),
    outline = Color(0xFF343944),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF421016),
    errorContainer = Color(0xFF652D35),
    onErrorContainer = Color(0xFFFFDADB),
)

private val MingJianTypography = Typography(
    headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
)

@Composable
fun MingJianTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MingJianColors,
        typography = MingJianTypography,
        content = content,
    )
}
