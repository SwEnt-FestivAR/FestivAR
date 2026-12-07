// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder

/** The test tags of the image views of the event forms that no screen sets for itself. */
object EventImageTestTags {
  /** The spinner shown while the image of the event loads. */
  const val LOADING = "eventImageLoading"
}

/** The corner radius of the dashed border of the image placeholder. */
private val PlaceholderCornerRadius = 12.dp

/** The width of the dashed border of the image placeholder, in pixels. */
private const val PLACEHOLDER_BORDER_WIDTH = 5f

/** The length of each dash and of each gap of that border, in pixels. */
private const val PLACEHOLDER_DASH_LENGTH = 10f

/** The space around the icon and below the text of the image placeholder. */
private val PlaceholderContentPadding = 20.dp

/** The size of the spinner of an image that loads. */
private val LoadingSpinnerSize = 16.dp

/** The width of the line of that spinner. */
private val LoadingSpinnerStroke = 2.dp

/** The space between the delete button and the corner of the image. */
private val DeleteButtonPadding = 8.dp

/** The size of the delete button of the image. */
private val DeleteButtonSize = 64.dp

/** The size of the icon in that button. */
private val DeleteIconSize = 42.dp

/** What the image placeholder shows above its text. */
enum class IconsType {
  CAM,
  WARNING,
  LOAD,
}

/**
 * A card with a dashed border, used as the "Add an image" button, and as the image while it loads
 * or after it failed to load.
 *
 * @param icon What is shown above [text]: a camera, a warning or a spinner.
 * @param text The text under the icon.
 * @param loadingTestTag The test tag of the spinner shown for [IconsType.LOAD].
 */
@Composable
fun ImagePlaceholderPicker(
    modifier: Modifier = Modifier,
    icon: IconsType,
    text: String,
    enabled: Boolean = true,
    onEditImageClick: () -> Unit = {},
    loadingTestTag: String = EventImageTestTags.LOADING,
) {
  // Source - https://stackoverflow.com/a/67039676
  // Posted by Gabriele Mariotti, modified by community. See post 'Timeline' for change history
  // Retrieved 2026-11-19, License - CC BY-SA 4.0
  val stroke =
      Stroke(
          width = PLACEHOLDER_BORDER_WIDTH,
          pathEffect =
              PathEffect.dashPathEffect(
                  floatArrayOf(PLACEHOLDER_DASH_LENGTH, PLACEHOLDER_DASH_LENGTH),
                  0f,
              ),
      )

  val outlineColor = MaterialTheme.colorScheme.outline
  Card(
      modifier =
          modifier.drawBehind {
            drawRoundRect(
                color = outlineColor,
                style = stroke,
                cornerRadius = CornerRadius(PlaceholderCornerRadius.toPx()),
            )
          },
      colors =
          CardColors(
              containerColor = MaterialTheme.colorScheme.outlineVariant,
              contentColor = MaterialTheme.colorScheme.onSurface,
              disabledContainerColor = MaterialTheme.colorScheme.outlineVariant,
              disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
      enabled = enabled,
      onClick = onEditImageClick,
  ) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      when (icon) {
        IconsType.CAM -> {
          Icon(
              imageVector = Icons.Outlined.CameraAlt,
              contentDescription = null,
              modifier = Modifier.fillMaxWidth().padding(PlaceholderContentPadding),
          )
        }
        IconsType.WARNING -> {
          Icon(
              imageVector = Icons.Outlined.Warning,
              contentDescription = null,
              modifier = Modifier.fillMaxWidth().padding(PlaceholderContentPadding),
          )
        }
        IconsType.LOAD -> {
          CircularProgressIndicator(
              modifier =
                  Modifier.padding(PlaceholderContentPadding)
                      .size(LoadingSpinnerSize)
                      .testTag(loadingTestTag),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              strokeWidth = LoadingSpinnerStroke,
          )
        }
      }
      Text(
          modifier = Modifier.fillMaxWidth().padding(bottom = PlaceholderContentPadding),
          text = text,
          textAlign = TextAlign.Center,
      )
    }
  }
}

/**
 * The image of an event form, no taller than it is wide, with a button to delete it. Tapping the
 * image replaces it.
 *
 * @param url Where the image is loaded from.
 * @param isSaving Whether the form is saving: the image and its button are then disabled.
 * @param hasImage Whether the form has an image to delete.
 * @param imagePreviewTestTag The test tag of the image.
 * @param deleteImageButtonTestTag The test tag of the delete button.
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun ImageViewer(
    url: String,
    modifier: Modifier = Modifier,
    isSaving: Boolean = false,
    hasImage: Boolean = true,
    onEditImageClick: () -> Unit = {},
    onDeleteImageClick: () -> Unit = {},
    imagePreviewTestTag: String,
    deleteImageButtonTestTag: String,
) {
  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    Card(
        modifier = Modifier.fillMaxWidth().heightIn(max = maxWidth),
        enabled = !isSaving,
        onClick = onEditImageClick,
    ) {
      GlideImage(
          model = url,
          contentDescription = stringResource(R.string.create_event_image_description),
          contentScale = ContentScale.FillWidth,
          failure =
              placeholder {
                ImagePlaceholderPicker(
                    icon = IconsType.WARNING,
                    text = stringResource(R.string.create_event_image_fail),
                    enabled = !isSaving,
                )
              },
          loading =
              placeholder {
                ImagePlaceholderPicker(
                    icon = IconsType.LOAD,
                    text = stringResource(R.string.create_event_image_load),
                    enabled = !isSaving,
                )
              },
          modifier = Modifier.fillMaxWidth().testTag(imagePreviewTestTag),
      )
    }
    IconButton(
        onClick = onDeleteImageClick,
        enabled = !isSaving && hasImage,
        modifier =
            Modifier.align(Alignment.BottomEnd)
                .padding(DeleteButtonPadding)
                .size(DeleteButtonSize)
                .testTag(deleteImageButtonTestTag),
        colors =
            IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
    ) {
      Icon(
          imageVector = Icons.Outlined.Delete,
          contentDescription = stringResource(R.string.create_event_image_del),
          modifier = Modifier.size(DeleteIconSize),
      )
    }
  }
}
