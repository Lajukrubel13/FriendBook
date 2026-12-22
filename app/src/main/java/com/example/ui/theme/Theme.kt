package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FriendBookLightColorScheme = lightColorScheme(
    primary = FriendBluePrimary,
    onPrimary = FriendBlueOnPrimary,
    primaryContainer = FriendBluePrimaryContainer,
    onPrimaryContainer = FriendBlueOnPrimaryContainer,
    secondary = FriendSkySecondary,
    onSecondary = FriendSkyOnSecondary,
    secondaryContainer = FriendSkySecondaryContainer,
    onSecondaryContainer = FriendSkyOnSecondaryContainer,
    tertiary = FriendVioletTertiary,
    onTertiary = FriendVioletOnTertiary,
    tertiaryContainer = FriendVioletTertiaryContainer,
    onTertiaryContainer = FriendVioletOnTertiaryContainer,
    error = FriendRoseDanger,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
)

private val FriendBookDarkColorScheme = darkColorScheme(
    primary = FriendBlueDarkPrimary,
    onPrimary = FriendBlueDarkOnPrimary,
    primaryContainer = FriendBlueDarkPrimaryContainer,
    onPrimaryContainer = FriendBlueDarkOnPrimaryContainer,
    secondary = FriendSkyDarkSecondary,
    onSecondary = FriendSkyDarkOnSecondary,
    secondaryContainer = FriendSkyDarkSecondaryContainer,
    onSecondaryContainer = FriendSkyDarkOnSecondaryContainer,
    tertiary = FriendVioletDarkTertiary,
    error = FriendRoseDanger,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
)

val FriendBookShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FriendBookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isBengali: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) FriendBookDarkColorScheme else FriendBookLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = friendBookTypography(isBengali),
        shapes = FriendBookShapes,
        content = content,
    )
}
