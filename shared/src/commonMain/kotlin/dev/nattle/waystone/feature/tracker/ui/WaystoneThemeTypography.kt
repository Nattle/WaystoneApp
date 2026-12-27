package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal fun trackerTypography(
    headingFamily: FontFamily,
    headingWeight: FontWeight,
    labelFamily: FontFamily,
    headlineLetterSpacing: androidx.compose.ui.unit.TextUnit,
) =
    Typography(
        headlineLarge =
            TextStyle(
                fontFamily = headingFamily,
                fontWeight = headingWeight,
                fontSize = 34.sp,
                lineHeight = 36.sp,
                letterSpacing = headlineLetterSpacing,
            ),
        headlineMedium =
            TextStyle(
                fontFamily = headingFamily,
                fontWeight = headingWeight,
                fontSize = 27.sp,
                lineHeight = 30.sp,
                letterSpacing = headlineLetterSpacing,
            ),
        headlineSmall =
            TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 25.sp,
            ),
        titleLarge =
            TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 24.sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 21.sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = headingFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                lineHeight = 19.sp,
            ),
        bodyLarge =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            ),
        bodySmall =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            ),
        labelLarge =
            TextStyle(
                fontFamily = labelFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.4.sp,
            ),
        labelMedium =
            TextStyle(
                fontFamily = labelFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.5.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = labelFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                letterSpacing = 0.7.sp,
            ),
    )
