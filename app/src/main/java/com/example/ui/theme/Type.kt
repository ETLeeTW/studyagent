package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * English and digits render with bundled Google Sans Flex.
 * CJK glyphs fall back to the device's Traditional Chinese Noto Sans CJK TC
 * via the explicit `zh-Hant-TW` locale list on every TextStyle below.
 */
val GoogleSansFlexFamily = FontFamily(Font(R.font.google_sans_flex, FontWeight.Normal))

private val TraditionalChineseLocaleList = LocaleList("zh-Hant-TW")

val MonoTimerTextStyle =
  TextStyle(
    fontFamily = GoogleSansFlexFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 52.sp,
    lineHeight = 58.sp,
    letterSpacing = (-1).sp,
    fontFeatureSettings = "tnum",
    localeList = TraditionalChineseLocaleList,
  )

val EditorialNumericStyle = MonoTimerTextStyle

val MonoBadgeTextStyle =
  TextStyle(
    fontFamily = GoogleSansFlexFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    fontFeatureSettings = "tnum",
    localeList = TraditionalChineseLocaleList,
  )

val Typography =
  Typography(
    displayLarge =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        letterSpacing = (-0.5).sp,
        localeList = TraditionalChineseLocaleList,
      ),
    displayMedium =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.25).sp,
        localeList = TraditionalChineseLocaleList,
      ),
    displaySmall =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 42.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    headlineLarge =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    headlineMedium =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    headlineSmall =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    titleLarge =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    titleMedium =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    titleSmall =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.15.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    bodySmall =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    labelLarge =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    labelMedium =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.35.sp,
        localeList = TraditionalChineseLocaleList,
      ),
    labelSmall =
      TextStyle(
        fontFamily = GoogleSansFlexFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
        localeList = TraditionalChineseLocaleList,
      ),
  )

/**
 * Material 3 Expressive emphasized typography roles for headlines, primary actions, and KPI callouts.
 */
object ExpressiveTypography {
  val headlineMediumEmphasized = Typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold)
  val titleLargeEmphasized = Typography.titleLarge.copy(fontWeight = FontWeight.Bold)
  val titleMediumEmphasized = Typography.titleMedium.copy(fontWeight = FontWeight.Bold)
  val labelLargeEmphasized = Typography.labelLarge.copy(fontWeight = FontWeight.Bold)
}
