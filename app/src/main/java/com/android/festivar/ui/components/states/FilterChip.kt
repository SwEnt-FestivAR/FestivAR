// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.states

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.ui.theme.AppTheme

/** Opacity of a disabled chip: the one Material gives to disabled content. */
private const val DISABLED_CHIP_ALPHA = 0.38f

/** The border width of a chip that is not selected. */
private val ChipBorderWidth = 1.dp

/** The height of a chip. */
private val ChipHeight = 32.dp

/** The gap between the label and the count of a chip. */
private val ChipContentSpacing = 6.dp

/** The horizontal padding of a chip. */
private val ChipHorizontalPadding = 12.dp

/**
 * Filter chip of the design: ink when [selected], outlined otherwise, with a [count] when there is
 * one.
 *
 * @param enabled Whether the chip can be tapped. A disabled one is faded and ignores taps.
 */
@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    count: Int? = null,
) {
  Surface(
      onClick = onClick,
      enabled = enabled,
      shape = CircleShape,
      color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
      border =
          if (selected) null else BorderStroke(ChipBorderWidth, MaterialTheme.colorScheme.outline),
      modifier =
          modifier.height(ChipHeight).alpha(if (enabled) 1f else DISABLED_CHIP_ALPHA).semantics {
            this.selected = selected
          },
  ) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ChipContentSpacing),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = ChipHorizontalPadding),
    ) {
      Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color =
              if (selected) MaterialTheme.colorScheme.onSecondaryContainer
              else MaterialTheme.colorScheme.onSurface,
      )
      if (count != null) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color =
                if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun FilterChipPreview() {
  AppTheme {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(8.dp)) {
      FilterChip(label = "All", count = 12, selected = true, onClick = {})
      FilterChip(label = "Ongoing", count = 3, selected = false, onClick = {})
    }
  }
}
