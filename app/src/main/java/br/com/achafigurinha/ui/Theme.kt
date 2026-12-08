package br.com.achafigurinha.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.text.NumberFormat
import java.util.Locale

object C {
    val Ground = Color(0xFFF7F6F2)
    val Ink = Color(0xFF16161D)
    val Muted = Color(0xFF5E5E6B)
    val Border = Color(0xFFE4E2DC)
    val Accent = Color(0xFF4F35E8)
    val AccentSoft = Color(0xFFECE9FF)
    val AccentDark = Color(0xFF3B24C4)
    val Ok = Color(0xFF166534)
    val OkSoft = Color(0xFFEAF7EE)
    val Gold = Color(0xFFE0A100)
}

@Composable
fun AchaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Accent,
            onPrimary = Color.White,
            primaryContainer = C.AccentSoft,
            onPrimaryContainer = C.AccentDark,
            secondaryContainer = C.AccentSoft,
            onSecondaryContainer = C.AccentDark,
            background = C.Ground,
            onBackground = C.Ink,
            surface = Color.White,
            onSurface = C.Ink,
            onSurfaceVariant = C.Muted,
            surfaceContainer = Color.White,
            surfaceContainerLow = Color.White,
            surfaceContainerHigh = Color.White,
            outline = C.Border,
            outlineVariant = C.Border,
        ),
        content = content,
    )
}

private val BR = NumberFormat.getIntegerInstance(Locale("pt", "BR"))

/** 2130 -> "2.130" */
fun Int.br(): String = BR.format(this)
