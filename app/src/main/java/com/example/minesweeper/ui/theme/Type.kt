package com.example.minesweeper.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.minesweeper.R

/**
 * Material 3 Expressive Typography (15 roles) using Google Sans Flex Rounded.
 * Sizes and line heights follow the M3E 41.1.19 type scale. Weight is used with
 * restraint: heavy weights are reserved for display/headlines, titles use Bold/SemiBold,
 * and body/label roles stay Medium/SemiBold so hierarchy reads as scale + tone + weight.
 */
val ChunkyFontFamily = FontFamily(
    Font(R.font.google_sans_flex_black, weight = FontWeight.Black),
    Font(R.font.google_sans_flex_extrabold, weight = FontWeight.ExtraBold),
    Font(R.font.google_sans_flex_bold, weight = FontWeight.Bold),
    Font(R.font.google_sans_flex_semibold, weight = FontWeight.SemiBold),
    Font(R.font.google_sans_flex_medium, weight = FontWeight.Medium),
    Font(R.font.google_sans_flex_regular, weight = FontWeight.Normal)
)

val ChunkyTypography = Typography(
    // Display: hero numerals and screen-defining titles
    displayLarge = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    // Headlines: large titles / result states
    headlineLarge = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    // Titles: cards, rows, toolbar
    titleLarge = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.10.sp
    ),
    // Body: supporting copy
    bodyLarge = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.50.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.40.sp
    ),
    // Labels: buttons, chips, metadata
    labelLarge = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.10.sp
    ),
    labelMedium = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.50.sp
    ),
    labelSmall = TextStyle(
        fontFamily = ChunkyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.50.sp
    )
)

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
