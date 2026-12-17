package com.example.ui.theme

import androidx.compose.ui.graphics.Color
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
val DarkOutline = Color(0xFF3B4B5B)

val ErrorRed = Color(0xFFBA1A1A)
val ErrorRedDark = Color(0xFFFFB4AB)

object StudySemanticColors {
  fun categoryColor(category: TaskCategory): Color =
    when (category) {
      TaskCategory.HOMEWORK -> Color(0xFF1B4965)
      TaskCategory.PRESENTATION -> Color(0xFFE07A5F)
      TaskCategory.PROJECT -> Color(0xFF2A9D8F)
      TaskCategory.EXAM -> Color(0xFFB55464)
      TaskCategory.OTHER -> Color(0xFF5C6B73)
    }

  fun priorityColor(priority: TaskPriority): Color =
    when (priority) {
      TaskPriority.HIGH -> Color(0xFFD64550)
      TaskPriority.MEDIUM -> Color(0xFFD9822B)
      TaskPriority.LOW -> Color(0xFF2A9D8F)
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

  fun courseColor(colorIndex: Int): Color =
    coursePalette[colorIndex.coerceIn(0, coursePalette.lastIndex)]
}
