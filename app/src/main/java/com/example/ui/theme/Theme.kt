package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette

private val OceanDarkColorScheme =
  darkColorScheme(
    primary = SkyBlueDark,
    onPrimary = Color(0xFF04263A),
    primaryContainer = PrussianContainerDark,
    onPrimaryContainer = OnPrussianContainerDark,
    secondary = SoftCoralDark,
    onSecondary = Color(0xFF421407),
    secondaryContainer = TerracottaContainerDark,
    onSecondaryContainer = OnTerracottaContainerDark,
    tertiary = MintTealDark,
    onTertiary = Color(0xFF02312C),
    tertiaryContainer = SageContainerDark,
    onTertiaryContainer = OnSageContainerDark,
    background = SlateDarkBackground,
    onBackground = LightInk,
    surface = SlateDarkSurface,
    onSurface = LightInk,
    surfaceVariant = SlateDarkSurfaceVariant,
    onSurfaceVariant = MutedInk,
    outline = DarkOutline,
    error = ErrorRedDark,
  )

private val OceanLightColorScheme =
  lightColorScheme(
    primary = PrussianBlue,
    onPrimary = Color.White,
    primaryContainer = PrussianBlueContainer,
    onPrimaryContainer = OnPrussianBlueContainer,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = SageTeal,
    onTertiary = Color.White,
    tertiaryContainer = SageTealContainer,
    onTertiaryContainer = OnSageTealContainer,
    background = WarmPaper,
    onBackground = InkPrimary,
    surface = WarmSurface,
    onSurface = InkPrimary,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    outline = OutlineSubtle,
    error = ErrorRed,
  )

private val TerracottaLightColorScheme =
  lightColorScheme(
    primary = Color(0xFFC85A3F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD1),
    onPrimaryContainer = Color(0xFF3E1207),
    secondary = Color(0xFF2A9D8F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC2EFE8),
    onSecondaryContainer = Color(0xFF052E29),
    tertiary = Color(0xFF1B4965),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD0E6F5),
    onTertiaryContainer = Color(0xFF062538),
    background = Color(0xFFFDF8F6),
    onBackground = Color(0xFF221916),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF221916),
    surfaceVariant = Color(0xFFF3E5E0),
    onSurfaceVariant = Color(0xFF5D4A44),
    outline = Color(0xFFD8C2BA),
    error = ErrorRed,
  )

private val TerracottaDarkColorScheme =
  darkColorScheme(
    primary = Color(0xFFFFB5A0),
    onPrimary = Color(0xFF5B1B0B),
    primaryContainer = Color(0xFF7D2E1A),
    onPrimaryContainer = Color(0xFFFFDBD1),
    secondary = MintTealDark,
    onSecondary = Color(0xFF02312C),
    secondaryContainer = SageContainerDark,
    onSecondaryContainer = OnSageContainerDark,
    tertiary = SkyBlueDark,
    onTertiary = Color(0xFF04263A),
    tertiaryContainer = PrussianContainerDark,
    onTertiaryContainer = OnPrussianContainerDark,
    background = Color(0xFF181210),
    onBackground = Color(0xFFF5E9E5),
    surface = Color(0xFF221A17),
    onSurface = Color(0xFFF5E9E5),
    surfaceVariant = Color(0xFF362A26),
    onSurfaceVariant = Color(0xFFC9B5AE),
    outline = Color(0xFF57443D),
    error = ErrorRedDark,
  )

private val ForestLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF1F7A6E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC2EFE8),
    onPrimaryContainer = Color(0xFF052E29),
    secondary = Color(0xFF1B4965),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD0E6F5),
    onSecondaryContainer = Color(0xFF062538),
    tertiary = Color(0xFFD9822B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE5C7),
    onTertiaryContainer = Color(0xFF3B1F00),
    background = Color(0xFFF5FAF8),
    onBackground = Color(0xFF12211E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF12211E),
    surfaceVariant = Color(0xFFE0ECE8),
    onSurfaceVariant = Color(0xFF425954),
    outline = Color(0xFFB9CEC8),
    error = ErrorRed,
  )

private val ForestDarkColorScheme =
  darkColorScheme(
    primary = Color(0xFF76C7BD),
    onPrimary = Color(0xFF02312C),
    primaryContainer = Color(0xFF104A43),
    onPrimaryContainer = Color(0xFFC2EFE8),
    secondary = SkyBlueDark,
    onSecondary = Color(0xFF04263A),
    secondaryContainer = PrussianContainerDark,
    onSecondaryContainer = OnPrussianContainerDark,
    tertiary = Color(0xFFFFBD78),
    onTertiary = Color(0xFF472700),
    tertiaryContainer = Color(0xFF663A00),
    onTertiaryContainer = Color(0xFFFFE5C7),
    background = Color(0xFF0E1715),
    onBackground = Color(0xFFE3F2EE),
    surface = Color(0xFF15221F),
    onSurface = Color(0xFFE3F2EE),
    surfaceVariant = Color(0xFF213530),
    onSurfaceVariant = Color(0xFFA0BBB4),
    outline = Color(0xFF38544D),
    error = ErrorRedDark,
  )

private val LavenderLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF5B569C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E0FF),
    onPrimaryContainer = Color(0xFF191352),
    secondary = Color(0xFFE07A5F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDBD1),
    onSecondaryContainer = Color(0xFF3E1207),
    tertiary = Color(0xFF2A9D8F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC2EFE8),
    onTertiaryContainer = Color(0xFF052E29),
    background = Color(0xFFF8F7FC),
    onBackground = Color(0xFF1A1929),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1929),
    surfaceVariant = Color(0xFFE9E7F4),
    onSurfaceVariant = Color(0xFF4B4963),
    outline = Color(0xFFC8C4DC),
    error = ErrorRed,
  )

private val LavenderDarkColorScheme =
  darkColorScheme(
    primary = Color(0xFFC6C1FF),
    onPrimary = Color(0xFF29246A),
    primaryContainer = Color(0xFF423D82),
    onPrimaryContainer = Color(0xFFE4E0FF),
    secondary = SoftCoralDark,
    onSecondary = Color(0xFF421407),
    secondaryContainer = TerracottaContainerDark,
    onSecondaryContainer = OnTerracottaContainerDark,
    tertiary = MintTealDark,
    onTertiary = Color(0xFF02312C),
    tertiaryContainer = SageContainerDark,
    onTertiaryContainer = OnSageContainerDark,
    background = Color(0xFF12111C),
    onBackground = Color(0xFFECEAF8),
    surface = Color(0xFF1A1826),
    onSurface = Color(0xFFECEAF8),
    surfaceVariant = Color(0xFF28263A),
    onSurfaceVariant = Color(0xFFB3B0CC),
    outline = Color(0xFF44415E),
    error = ErrorRedDark,
  )

val StudyShapes =
  Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
  )

object ExpressiveMotion {
  fun <T> spatialSpring() =
    spring<T>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

  fun <T> fastSpring() =
    spring<T>(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)

  fun <T> effectsSpring() =
    spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)

  fun <T> chartSpring() =
    spring<T>(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)
}

@Composable
fun StudyPlannerTheme(
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  themePalette: AppThemePalette = AppThemePalette.OCEAN,
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val darkTheme =
    when (themeMode) {
      AppThemeMode.SYSTEM -> systemDark
      AppThemeMode.LIGHT -> false
      AppThemeMode.DARK -> true
    }

  val targetScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      themePalette == AppThemePalette.TERRACOTTA ->
        if (darkTheme) TerracottaDarkColorScheme else TerracottaLightColorScheme
      themePalette == AppThemePalette.FOREST ->
        if (darkTheme) ForestDarkColorScheme else ForestLightColorScheme
      themePalette == AppThemePalette.LAVENDER ->
        if (darkTheme) LavenderDarkColorScheme else LavenderLightColorScheme
      else -> if (darkTheme) OceanDarkColorScheme else OceanLightColorScheme
    }

  val animatedScheme = animateColorScheme(targetScheme)

  MaterialTheme(
    colorScheme = animatedScheme,
    typography = Typography,
    shapes = StudyShapes,
    content = content,
  )
}

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
  val spec = ExpressiveMotion.effectsSpring<Color>()
  val primary by animateColorAsState(target.primary, spec, label = "theme_primary")
  val onPrimary by animateColorAsState(target.onPrimary, spec, label = "theme_onPrimary")
  val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "theme_primaryContainer")
  val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "theme_onPrimaryContainer")
  val secondary by animateColorAsState(target.secondary, spec, label = "theme_secondary")
  val onSecondary by animateColorAsState(target.onSecondary, spec, label = "theme_onSecondary")
  val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "theme_secondaryContainer")
  val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "theme_onSecondaryContainer")
  val tertiary by animateColorAsState(target.tertiary, spec, label = "theme_tertiary")
  val onTertiary by animateColorAsState(target.onTertiary, spec, label = "theme_onTertiary")
  val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "theme_tertiaryContainer")
  val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "theme_onTertiaryContainer")
  val background by animateColorAsState(target.background, spec, label = "theme_background")
  val onBackground by animateColorAsState(target.onBackground, spec, label = "theme_onBackground")
  val surface by animateColorAsState(target.surface, spec, label = "theme_surface")
  val onSurface by animateColorAsState(target.onSurface, spec, label = "theme_onSurface")
  val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "theme_surfaceVariant")
  val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "theme_onSurfaceVariant")
  val outline by animateColorAsState(target.outline, spec, label = "theme_outline")

  return target.copy(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = onSecondary,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = onTertiary,
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    background = background,
    onBackground = onBackground,
    surface = surface,
    onSurface = onSurface,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = onSurfaceVariant,
    outline = outline,
  )
}
