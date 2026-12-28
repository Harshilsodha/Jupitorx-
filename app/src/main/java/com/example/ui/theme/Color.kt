package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Light Palette
val LightBackground = Color(0xFFF3F6FD)
val LightCard = Color(0xFFFFFFFF)
val LightTextPrimary = Color(0xFF0C1636)
val LightTextSecondary = Color(0xFF56617F)
val LightAccent = Color(0xFF2563EB)
val LightCardBorder = Color(0xFF0C1636).copy(alpha = 0.07f)
val LightDivider = Color(0xFF0C1636).copy(alpha = 0.06f)

// Dark Palette
val DarkBackground = Color(0xFF070B18)
val DarkCard = Color(0xFF121830)
val DarkTextPrimary = Color(0xFFEEF2FF)
val DarkTextSecondary = Color(0xFF9AA6C8)
val DarkAccent = Color(0xFF6E9BFF)
val DarkCardBorder = Color(0xFFEEF2FF).copy(alpha = 0.09f)
val DarkDivider = Color(0xFFEEF2FF).copy(alpha = 0.07f)

// File Type Colors
val FilePdfColor = Color(0xFFE5484D)
val FileWordColor = Color(0xFF2F6FED)
val FileExcelColor = Color(0xFF1F9D63)
val FileSlidesColor = Color(0xFFD94826)
val FileImageColor = Color(0xFFF08C00)
val FileTextColor = Color(0xFF7A5AF8)

// Reader Paper Modes
val SepiaOuterBackground = Color(0xFFEFE5D3)
val SepiaPageBackground = Color(0xFFF6EFE2)
val SepiaTextPrimary = Color(0xFF3B2F23)
val SepiaTextSecondary = Color(0xFF736252)

val OledBackground = Color(0xFF000000)
val OledCard = Color(0xFF0E1118)
val OledTextPrimary = Color(0xFFE8ECF6)
val OledTextSecondary = Color(0xFF929EB8)

// Living Sky Gradients by Time of Day
val SkyMorningTop = Color(0xFF2456D6)
val SkyMorningBottom = Color(0xFF6FA8FF)

val SkyDayTop = Color(0xFF1D55E8)
val SkyDayBottom = Color(0xFF5B9BFF)

val SkyEveningTop = Color(0xFF4B3FB5)
val SkyEveningBottom = Color(0xFFE9809A)

val SkyNightTop = Color(0xFF0A1030)
val SkyNightBottom = Color(0xFF243A7A)

// Glass Tint Tokens (lightweight frosted surfaces, no live GPU blur needed)
val GlassTintLightFrosted = Color.White.copy(alpha = 0.92f)
val GlassTintDarkFrosted = Color(0xFF121830).copy(alpha = 0.92f)
val GlassTintLightClear = Color.White.copy(alpha = 0.80f)
val GlassTintDarkClear = Color(0xFF121830).copy(alpha = 0.82f)
val GlassFallbackLight = Color.White.copy(alpha = 0.92f)
val GlassFallbackDark = Color(0xFF121830).copy(alpha = 0.92f)

// Glass Border Gradient Stops
val GlassBorderTop = Color.White.copy(alpha = 0.60f)
val GlassBorderBottom = Color.White.copy(alpha = 0.15f)
val GlassBorderDarkTop = Color.White.copy(alpha = 0.28f)
val GlassBorderDarkBottom = Color.White.copy(alpha = 0.08f)

// Subtle Scrim / Shadows
val SubtleScrim = Color(0xFF070B18).copy(alpha = 0.38f)
