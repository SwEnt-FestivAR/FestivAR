// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.forms

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.festivar.ui.theme.AppTheme

private val StepperShape = RoundedCornerShape(12.dp)

// Where the label sits on the top border, to look like the floating label of FestivarTextField
// (Material draws that one itself, so there is no shared value to reuse). The vertical offset is
// about half the label's line height, so the label is centred on the border line.
private val LabelOffsetX = 11.dp
private val LabelOffsetY = (-9).dp
private val LabelFontSize = 12.sp

/** The lowest number of a stepper by default. */
private const val DEFAULT_MIN_VALUE = 1

/** The border width of the stepper. */
private val StepperBorderWidth = 1.dp

/** The height of the stepper. */
private val StepperHeight = 56.dp

/** The horizontal padding inside the stepper, around its buttons. */
private val StepperHorizontalPadding = 8.dp

/** The horizontal padding of the label, which cuts the border line. */
private val LabelHorizontalPadding = 4.dp

/** The size of a stepper button. */
private val StepperButtonSize = 32.dp

/** The size of the icon in a stepper button. */
private val StepperButtonIconSize = 20.dp

/**
 * Number stepper in the FestivAR style, as in the Figma "Stepper": the same outlined surface and
 * floating label as [FestivarTextField], with the number between a minus and a plus button. The
 * number can only change by one at a time, so it is never empty or invalid, and it never goes below
 * [minValue] or above [maxValue]: the minus and the plus button are disabled there.
 *
 * Pass a test tag through [modifier]; its semantics carry the [value] as state description. The
 * buttons take their own tags through [decreaseModifier] and [increaseModifier].
 *
 * @param value The current number.
 * @param label The label sitting on the border, e.g. "People needed".
 * @param onDecrease Called when the minus button is tapped. It is never called at [minValue].
 * @param onIncrease Called when the plus button is tapped. It is never called at [maxValue].
 * @param decreaseDescription Accessibility description of the minus button.
 * @param increaseDescription Accessibility description of the plus button.
 * @param minValue The lowest number, where the minus button is disabled.
 * @param maxValue The highest number, where the plus button is disabled. Typed digits are cut to
 *   the number of digits it has.
 * @param typeable Whether the number can be entered with the keyboard.
 * @param onValueChange Called with typed digits, which can be empty. An owner that cannot use them
 *   sets [value] below [minValue]: the field then keeps what was typed.
 */
@Composable
fun FestivarStepper(
    value: Int,
    label: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    decreaseDescription: String,
    increaseDescription: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    minValue: Int = DEFAULT_MIN_VALUE,
    maxValue: Int = Int.MAX_VALUE,
    typeable: Boolean = false,
    onValueChange: (String) -> Unit = {},
    decreaseModifier: Modifier = Modifier,
    increaseModifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  var typedValue by remember { mutableStateOf(value.toString()) }
  // What is typed stays while it stands for the value, an empty field for a value below the
  // minimum: the field is not filled again under the fingers. A value changed from outside (a
  // button, a reload) shows instead.
  val shownValue =
      if ((typedValue.toIntOrNull() ?: (minValue - 1)) == value) typedValue else value.toString()
  Box(
      modifier =
          modifier.fillMaxWidth().semantics {
            contentDescription = label
            stateDescription = value.toString()
          }
  ) {
    Surface(
        shape = StepperShape,
        color = colors.surfaceContainerLowest,
        border = BorderStroke(StepperBorderWidth, colors.outline),
        modifier = Modifier.fillMaxWidth().height(StepperHeight),
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = StepperHorizontalPadding),
      ) {
        StepperButton(
            icon = Icons.Rounded.Remove,
            description = decreaseDescription,
            enabled = enabled && value > minValue,
            onClick = onDecrease,
            modifier = decreaseModifier,
        )
        if (typeable) {
          BasicTextField(
              value = shownValue,
              onValueChange = {
                // Cutting by length is exact only while the maximum is all nines (9, 99, 999): with
                // another maximum the number itself must be compared as well.
                val digits = it.filter(Char::isDigit).take(maxValue.toString().length)
                typedValue = digits
                onValueChange(digits)
              },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              textStyle =
                  MaterialTheme.typography.bodyLarge.copy(
                      color = colors.onSurface,
                      textAlign = TextAlign.Center,
                  ),
              modifier = Modifier.weight(1f),
          )
        } else {
          Text(
              text = value.toString(),
              style = MaterialTheme.typography.bodyLarge,
              color = colors.onSurface,
              textAlign = TextAlign.Center,
              modifier = Modifier.weight(1f),
          )
        }
        StepperButton(
            icon = Icons.Rounded.Add,
            description = increaseDescription,
            enabled = enabled && value < maxValue,
            onClick = onIncrease,
            modifier = increaseModifier,
        )
      }
    }
    // The label sits on the border, on the surface color so that it cuts the line.
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = LabelFontSize),
        color = colors.onSurfaceVariant,
        modifier =
            Modifier.offset(x = LabelOffsetX, y = LabelOffsetY)
                .background(colors.surfaceContainerLowest)
                .padding(horizontal = LabelHorizontalPadding),
    )
  }
}

/**
 * Tonal round button of the stepper: 32dp, with a 20dp icon. When disabled it takes Material's own
 * disabled colors.
 */
@Composable
private fun StepperButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  FilledTonalIconButton(
      onClick = onClick,
      enabled = enabled,
      shape = CircleShape,
      colors =
          IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = colors.surfaceContainerHigh,
              contentColor = colors.onSurface,
          ),
      modifier = modifier.size(StepperButtonSize),
  ) {
    Icon(icon, contentDescription = description, modifier = Modifier.size(StepperButtonIconSize))
  }
}

@Preview(showBackground = true)
@Composable
internal fun FestivarStepperPreview() {
  AppTheme {
    Box(modifier = Modifier.padding(20.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        FestivarStepper(
            value = 3,
            label = "People needed",
            onDecrease = {},
            onIncrease = {},
            decreaseDescription = "Decrease",
            increaseDescription = "Increase",
        )
        FestivarStepper(
            value = 1,
            label = "People needed",
            onDecrease = {},
            onIncrease = {},
            decreaseDescription = "Decrease",
            increaseDescription = "Increase",
        )
      }
    }
  }
}
