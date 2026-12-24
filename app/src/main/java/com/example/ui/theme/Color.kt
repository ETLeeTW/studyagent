package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.CategoryColorOption
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority

val PrussianBlue = Color(0xFF1B4965)
val PrussianBlueContainer = Color(0xFFD0E6F5)
val OnPrussianBlueContainer = Color(0xFF062538)

val Terracotta = Color(0xFFE07A5F)
val TerracottaContainer = Color(0xFFFFDBD1)
val OnTerracottaContainer = Color(0xFF3E1207)

val SageTeal = Color(0xFF2A9D8F)
val SageTealContainer = Color(0xFFC2EFE8)
val OnSageTealContainer = Color(0xFF052E29)

val WarmPaper = Color(0xFFF7F8FA)
val WarmSurface = Color(0xFFFFFFFF)
val WarmSurfaceVariant = Color(0xFFE6ECF0)
val InkPrimary = Color(0xFF16202A)
val InkSecondary = Color(0xFF4B5B6B)
val OutlineSubtle = Color(0xFFC4CFD9)
val OutlineVariantLight = Color(0xFFD9E2EA)

// Ocean Light Surface Container Hierarchy
val OceanSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val OceanSurfaceContainerLowLight = Color(0xFFF2F5F8)
val OceanSurfaceContainerLight = Color(0xFFECEFF3)
val OceanSurfaceContainerHighLight = Color(0xFFE5EAEE)
val OceanSurfaceContainerHighestLight = Color(0xFFDFE5EA)

// Dark Theme Tokens
val SkyBlueDark = Color(0xFF8ECAE6)
val PrussianContainerDark = Color(0xFF133A52)
val OnPrussianContainerDark = Color(0xFFD0E6F5)

val SoftCoralDark = Color(0xFFF2A68D)
val TerracottaContainerDark = Color(0xFF5A2416)
val OnTerracottaContainerDark = Color(0xFFFFDBD1)

val MintTealDark = Color(0xFF76C7BD)
val SageContainerDark = Color(0xFF104A43)
val OnSageContainerDark = Color(0xFFC2EFE8)

val SlateDarkBackground = Color(0xFF0F151B)
val SlateDarkSurface = Color(0xFF17202A)
val SlateDarkSurfaceVariant = Color(0xFF23303E)
val LightInk = Color(0xFFEBF1F6)
val MutedInk = Color(0xFF9FB0C0)
val DarkOutline = Color(0xFF4F6070)
val OutlineVariantDark = Color(0xFF2F3D4B)

// Ocean Dark Surface Container Hierarchy
val OceanSurfaceContainerLowestDark = Color(0xFF0A0F14)
val OceanSurfaceContainerLowDark = Color(0xFF141C24)
val OceanSurfaceContainerDark = Color(0xFF19222C)
val OceanSurfaceContainerHighDark = Color(0xFF212D39)
val OceanSurfaceContainerHighestDark = Color(0xFF2B3947)

val ErrorRed = Color(0xFFBA1A1A)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

val ErrorRedDark = Color(0xFFFFB4AB)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)

object StudySemanticColors {
  val categoryPalette: List<CategoryColorOption> =
    listOf(
      CategoryColorOption("普魯士藍", 0xFF1B4965),
      CategoryColorOption("赤陶橘", 0xFFE07A5F),
      CategoryColorOption("鼠尾草綠", 0xFF2A9D8F),
      CategoryColorOption("莓果紅", 0xFFB55464),
      CategoryColorOption("靛紫", 0xFF5B569C),
      CategoryColorOption("琥珀金", 0xFFD9822B),
      CategoryColorOption("青瓷藍", 0xFF00838F),
      CategoryColorOption("玫瑰粉", 0xFFC25975),
      CategoryColorOption("苔蘚綠", 0xFF558B2F),
      CategoryColorOption("石墨灰", 0xFF5C6B73),
    )

  fun categoryColor(category: TaskCategory): Color = Color(category.defaultColorHex)

  fun categoryColor(colorHex: Long?): Color =
    Color(colorHex ?: TaskCategory.OTHER.defaultColorHex)

  fun categoryColor(categoryKey: String, categoriesByKey: Map<String, TaskCategoryEntity>): Color {
    val entityColor = categoriesByKey[categoryKey]?.colorHex
    if (entityColor != null) return Color(entityColor)
    val fallback =
      runCatching { TaskCategory.valueOf(categoryKey) }.getOrDefault(TaskCategory.OTHER)
    return Color(fallback.defaultColorHex)
  }

  fun priorityColor(priority: TaskPriority, darkTheme: Boolean = false): Color =
    when (priority) {
      TaskPriority.HIGH -> if (darkTheme) Color(0xFFFF8990) else Color(0xFFC93B47)
      TaskPriority.MEDIUM -> if (darkTheme) Color(0xFFFFBD70) else Color(0xFFC9731A)
      TaskPriority.LOW -> if (darkTheme) Color(0xFF76D6CA) else Color(0xFF1F877A)
    }

  val coursePalette: List<Color> =
    listOf(
      Color(0xFF1B4965),
      Color(0xFF2A9D8F),
      Color(0xFFE07A5F),
      Color(0xFF5B63B7),
      Color(0xFF8C5E58),
      Color(0xFF3D7A8A),
    )

  val coursePaletteDark: List<Color> =
    listOf(
      Color(0xFF8ECAE6),
      Color(0xFF76C7BD),
      Color(0xFFF2A68D),
      Color(0xFFBEC2FF),
      Color(0xFFDAB1AB),
      Color(0xFF93D1E0),
    )

  fun courseColor(colorIndex: Int, darkTheme: Boolean = false): Color {
    val palette = if (darkTheme) coursePaletteDark else coursePalette
    return palette[colorIndex.coerceIn(0, palette.lastIndex)]
  }
}
