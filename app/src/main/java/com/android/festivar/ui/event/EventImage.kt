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

enum class IconsType {
  CAM,
  WARNING,
  LOAD,
}

/**
 * This composable can be the "Add an Image" button, the fallback in the case the image fails to
 * load or the image loading
 *
 * @param icon the icon to display
 * @param text the text to display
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
          width = 5f,
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f),
      )

  val outlineColor = MaterialTheme.colorScheme.outline
  Card(
      modifier =
          modifier.drawBehind {
            drawRoundRect(
                color = outlineColor,
                style = stroke,
                cornerRadius = CornerRadius(12.dp.toPx()),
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
              modifier = Modifier.fillMaxWidth(1f).padding(20.dp),
          )
        }
        IconsType.WARNING -> {
          Icon(
              imageVector = Icons.Outlined.Warning,
              contentDescription = null,
              modifier = Modifier.fillMaxWidth(1f).padding(20.dp),
          )
        }
        IconsType.LOAD -> {
          CircularProgressIndicator(
              modifier = Modifier.padding(20.dp).size(16.dp).testTag(loadingTestTag),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              strokeWidth = 2.dp,
          )
        }
      }
      Text(
          modifier = Modifier.fillMaxWidth(1f).padding(bottom = 20.dp),
          text = text,
          textAlign = TextAlign.Center,
      )
    }
  }
}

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
  // This forces the image to not be shown taller than a square
  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    Card(
        modifier = Modifier.fillMaxWidth().heightIn(max = maxWidth),
        enabled = !isSaving,
        onClick = onEditImageClick,
    ) {
      GlideImage(
          model = url,
          contentDescription = stringResource(R.string.create_event_title),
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
                .padding(8.dp)
                .size(64.dp)
                .testTag(deleteImageButtonTestTag),
        colors =
            androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
    ) {
      Icon(
          imageVector = Icons.Outlined.Delete,
          contentDescription = stringResource(R.string.create_event_image_del),
          modifier = Modifier.size(42.dp),
      )
    }
  }
}
