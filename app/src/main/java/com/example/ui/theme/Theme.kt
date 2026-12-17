package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme =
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

private val LightColorScheme =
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
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = StudyShapes,
    content = content,
  )
}
