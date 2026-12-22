package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Vibrant Sunset Gradient Social Palette (Light) — Violet -> Magenta-Pink -> Coral
val FriendBluePrimary = Color(0xFFEC2F6E)
val FriendBlueOnPrimary = Color(0xFFFFFFFF)
val FriendBluePrimaryContainer = Color(0xFFFFE6EE)
val FriendBlueOnPrimaryContainer = Color(0xFF7D0A37)

val FriendSkySecondary = Color(0xFFFF6E40)
val FriendSkyOnSecondary = Color(0xFFFFFFFF)
val FriendSkySecondaryContainer = Color(0xFFFFECE5)
val FriendSkyOnSecondaryContainer = Color(0xFF7A270B)

val FriendVioletTertiary = Color(0xFF8E3BFA)
val FriendVioletOnTertiary = Color(0xFFFFFFFF)
val FriendVioletTertiaryContainer = Color(0xFFF1E6FF)
val FriendVioletOnTertiaryContainer = Color(0xFF3E0A80)

val FriendEmeraldOnline = Color(0xFF12B76A)
val FriendAmberWarning = Color(0xFFF59E0B)
val FriendRoseDanger = Color(0xFFFF4D4F)

val LightBackground = Color(0xFFFAF9FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF3F1F9)
val LightSurfaceContainerLow = Color(0xFFFDFCFE)
val LightSurfaceContainerHigh = Color(0xFFECE8F5)
val LightOnBackground = Color(0xFF111318)
val LightOnSurface = Color(0xFF111318)
val LightOnSurfaceVariant = Color(0xFF6B7280)
val LightOutline = Color(0xFFDCD9E8)
val LightOutlineVariant = Color(0xFFEEEBF5)

// Obsidian Charcoal & Luminous Sunset Palette (Dark)
val FriendBlueDarkPrimary = Color(0xFFFF6B9D)
val FriendBlueDarkOnPrimary = Color(0xFF4A031E)
val FriendBlueDarkPrimaryContainer = Color(0xFF5D1333)
val FriendBlueDarkOnPrimaryContainer = Color(0xFFFFD8E5)

val FriendSkyDarkSecondary = Color(0xFFFF9A6B)
val FriendSkyDarkOnSecondary = Color(0xFF4D1A06)
val FriendSkyDarkSecondaryContainer = Color(0xFF5E220D)
val FriendSkyDarkOnSecondaryContainer = Color(0xFFFFE2D4)

val FriendVioletDarkTertiary = Color(0xFFB580FF)

val DarkBackground = Color(0xFF0E0F14)
val DarkSurface = Color(0xFF161822)
val DarkSurfaceVariant = Color(0xFF212432)
val DarkSurfaceContainerLow = Color(0xFF12141C)
val DarkSurfaceContainerHigh = Color(0xFF292D3E)
val DarkOnBackground = Color(0xFFF5F5FA)
val DarkOnSurface = Color(0xFFF5F5FA)
val DarkOnSurfaceVariant = Color(0xFFA6AABF)
val DarkOutline = Color(0xFF3A3F57)
val DarkOutlineVariant = Color(0xFF262A3C)

// Reusable 3-stop brand gradient matching the reference theme (Violet -> Magenta-Pink -> Coral)
val FriendBookBrandGradientColors = listOf(
    FriendVioletTertiary,
    FriendBluePrimary,
    FriendSkySecondary,
)

fun friendBookBrandBrush(): Brush = Brush.linearGradient(FriendBookBrandGradientColors)
