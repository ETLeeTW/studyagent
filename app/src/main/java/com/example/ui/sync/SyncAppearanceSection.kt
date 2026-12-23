package com.example.ui.sync

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ScreenOrientationMode
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveDropdownField
import com.example.ui.components.ExpressiveSectionCard

private val POMODORO_DEFAULT_OPTIONS = listOf(15, 25, 45, 50)

@Composable
internal fun AppearanceAndDisplaySection(
  uiState: SyncUiState,
  onSelectThemeMode: (AppThemeMode) -> Unit,
  onSelectThemePalette: (AppThemePalette) -> Unit,
  onToggleDynamicColor: (Boolean) -> Unit,
  onSelectOrientation: (ScreenOrientationMode) -> Unit,
  onSelectPomodoroDefault: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  ExpressiveSectionCard(
    title = "外觀與顯示",
    icon = Icons.Default.Palette,
    modifier = modifier.testTag("appearance_settings_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "色彩模式",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ExpressiveConnectedSegmentedRow(
        items = AppThemeMode.entries,
        selectedItem = uiState.preferences.themeMode,
        onSelect = onSelectThemeMode,
        labelOf = { it.label },
        tagOf = { _, mode -> "theme_mode_${mode.name.lowercase()}" },
      )
    }

    ExpressiveDropdownField(
      label = "主題色盤",
      options = AppThemePalette.entries,
      selectedOption = uiState.preferences.themePalette,
      onSelect = onSelectThemePalette,
      labelOf = { it.label },
      descriptionOf = { it.description },
      swatchColorOf = { Color(it.swatchHex) },
      fieldTestTag = "theme_palette_dropdown",
      itemTagOf = { _, palette -> "palette_option_${palette.name.lowercase()}" },
    )

    // Live Material 3 Expressive palette swatch preview
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      modifier = Modifier.fillMaxWidth().testTag("theme_palette_preview_card"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1.2f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "主色",
              maxLines = 1,
              softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.weight(1f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "容器",
              maxLines = 1,
              softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.weight(1f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "次色",
              maxLines = 1,
              softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.tertiaryContainer,
          modifier = Modifier.weight(1f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "強調",
              maxLines = 1,
              softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Default.ColorLens,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "動態色彩 (Material You)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Switch(
          checked = uiState.preferences.dynamicColorEnabled,
          thumbContent = {
            Icon(
              imageVector = if (uiState.preferences.dynamicColorEnabled) Icons.Default.Check else Icons.Default.Close,
              contentDescription = null,
              modifier = Modifier.size(SwitchDefaults.IconSize),
            )
          },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
              checkedTrackColor = MaterialTheme.colorScheme.primary,
              checkedIconColor = MaterialTheme.colorScheme.primary,
              uncheckedThumbColor = MaterialTheme.colorScheme.outline,
              uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              uncheckedBorderColor = MaterialTheme.colorScheme.outline,
              uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
          onCheckedChange = onToggleDynamicColor,
          modifier = Modifier.testTag("dynamic_color_switch"),
        )
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Default.ScreenRotation,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "螢幕顯示方向",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ExpressiveConnectedSegmentedRow(
        items = ScreenOrientationMode.entries,
        selectedItem = uiState.preferences.screenOrientationMode,
        onSelect = onSelectOrientation,
        labelOf = { it.label },
        tagOf = { _, mode -> "orientation_${mode.name.lowercase()}" },
      )
    }

    ExpressiveDropdownField(
      label = "番茄鐘預設時長",
      options = POMODORO_DEFAULT_OPTIONS,
      selectedOption = uiState.preferences.pomodoroFocusMinutes,
      onSelect = onSelectPomodoroDefault,
      labelOf = { "$it 分鐘" },
      leadingIcon = Icons.Default.Timer,
      fieldTestTag = "pomodoro_default_dropdown",
      itemTagOf = { _, mins -> "pomodoro_default_option_$mins" },
    )
  }
}
