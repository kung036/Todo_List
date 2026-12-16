package com.example.todo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Grass,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE7FC),
    onPrimaryContainer = Color(0xFF0B2A66),
    background = Color(0xFFF3F6FB),
    onBackground = Color(0xFF1A1E26),
    surface = Color.White,
    onSurface = Color(0xFF1A1E26),
    surfaceVariant = Color(0xFFE5EBF4),
    onSurfaceVariant = Color(0xFF687081),
    outline = Color(0xFFC6CFDD),
    error = Color(0xFFD1453B),
)

private val DarkColors = darkColorScheme(
    primary = GrassDark,
    onPrimary = Color(0xFF071A40),
    primaryContainer = Color(0xFF1E3566),
    onPrimaryContainer = Color(0xFFD6E2FF),
    background = Color(0xFF10131A),
    onBackground = Color(0xFFE2E6EE),
    surface = Color(0xFF1A1E27),
    onSurface = Color(0xFFE2E6EE),
    surfaceVariant = Color(0xFF283040),
    onSurfaceVariant = Color(0xFF9CA5B6),
    outline = Color(0xFF3E4758),
    error = Color(0xFFFF7A6E),
)

@Composable
fun Todo_ListTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
    ) {
        // 패널(Surface) 밖에 놓인 글자도 테마 색을 따르게 (기본값은 검정이라 다크 모드에서 안 보인다)
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
    }
}
