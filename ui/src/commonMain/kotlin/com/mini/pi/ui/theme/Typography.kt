package com.mini.pi.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mini.pi.ui.generated.resources.Res
import com.mini.pi.ui.generated.resources.inter_bold
import com.mini.pi.ui.generated.resources.inter_medium
import com.mini.pi.ui.generated.resources.inter_regular
import com.mini.pi.ui.generated.resources.inter_semibold
import com.mini.pi.ui.generated.resources.jetbrains_mono_medium
import com.mini.pi.ui.generated.resources.jetbrains_mono_regular
import org.jetbrains.compose.resources.Font

object MiniPiTypography {
    @Composable
    fun typography(): Typography {
        val family = interFamily()
        return Typography()
            .withDisplayAndHeadline(family)
            .withTitles(family)
            .withBodies(family)
            .withLabels(family)
    }

    @Composable
    fun codeSmall(): TextStyle = TextStyle(
        fontFamily = monoFamily(),
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 20.sp,
    )

    @Composable
    private fun interFamily(): FontFamily = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_medium, FontWeight.Medium),
        Font(Res.font.inter_semibold, FontWeight.SemiBold),
        Font(Res.font.inter_bold, FontWeight.Bold),
    )

    @Composable
    private fun monoFamily(): FontFamily = FontFamily(
        Font(Res.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(Res.font.jetbrains_mono_medium, FontWeight.Medium),
    )
}

private fun Typography.withDisplayAndHeadline(family: FontFamily): Typography = copy(
    displayLarge = typeStyle(family, FontWeight.Bold, 57, 64),
    displayMedium = typeStyle(family, FontWeight.Bold, 45, 52),
    displaySmall = typeStyle(family, FontWeight.Bold, 28, 36),
    headlineLarge = typeStyle(family, FontWeight.SemiBold, 32, 40),
    headlineMedium = typeStyle(family, FontWeight.SemiBold, 28, 36),
    headlineSmall = typeStyle(family, FontWeight.SemiBold, 24, 32),
)

private fun Typography.withTitles(family: FontFamily): Typography = copy(
    titleLarge = typeStyle(family, FontWeight.SemiBold, 22, 30),
    titleMedium = typeStyle(family, FontWeight.SemiBold, 16, 24),
    titleSmall = typeStyle(family, FontWeight.SemiBold, 14, 20),
)

private fun Typography.withBodies(family: FontFamily): Typography = copy(
    bodyLarge = typeStyle(family, FontWeight.Normal, 15, 23),
    bodyMedium = typeStyle(family, FontWeight.Normal, 14, 21),
    bodySmall = typeStyle(family, FontWeight.Normal, 12, 18),
)

private fun Typography.withLabels(family: FontFamily): Typography = copy(
    labelLarge = typeStyle(family, FontWeight.Medium, 14, 20),
    labelMedium = typeStyle(family, FontWeight.Medium, 12, 18),
    labelSmall = typeStyle(family, FontWeight.Medium, 11, 16),
)

private fun typeStyle(family: FontFamily, weight: FontWeight, size: Int, lineHeight: Int): TextStyle =
    TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
    )
