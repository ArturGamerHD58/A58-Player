package com.amusicas.vlcsync.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized spacing and geometry tokens for easy visual tuning.
 */
object A58Tokens {
    val ScreenHorizontalPadding = 16.dp
    val SectionSpacing = 22.dp
    val CardRadius = 14.dp
    val ChipRadius = 20.dp
    val SideRailWidth = 84.dp
    val TopBarHeight = 58.dp
    val BottomNavHeight = 64.dp
    val BorderWidth = 1.dp
}

private val A58DarkColorScheme = darkColorScheme(
    primary = A58Orange,
    onPrimary = Color.White,
    primaryContainer = A58OrangeSoft,
    onPrimaryContainer = A58Orange,
    secondary = A58Blue,
    onSecondary = Color.White,
    secondaryContainer = A58BlueSoft,
    onSecondaryContainer = A58Blue,
    tertiary = A58Success,
    onTertiary = Color.White,
    background = A58Background,
    onBackground = A58TextPrimary,
    surface = A58Surface,
    onSurface = A58TextPrimary,
    surfaceVariant = A58SurfaceElevated,
    onSurfaceVariant = A58TextSecondary,
    surfaceContainerLowest = A58Background,
    surfaceContainerLow = A58SurfaceDim,
    surfaceContainer = A58Surface,
    surfaceContainerHigh = A58SurfaceElevated,
    outline = A58Border,
    outlineVariant = A58Border,
    error = A58Danger,
    onError = Color.White,
    errorContainer = A58DangerSoft,
    onErrorContainer = A58Danger
)

private val A58Typography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium
    )
)

private val A58Shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun A58PlayerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = A58DarkColorScheme,
        typography = A58Typography,
        shapes = A58Shapes,
        content = content
    )
}
