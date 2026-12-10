// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder

/** The type of file the image picker of the event forms lets the user choose. */
internal const val EVENT_IMAGE_MIME_TYPE = "image/*"

/** The space above the image area of an event form. */
private val ImageAreaTopPadding = 5.dp

/** The space between the image area and the fields of an event form. */
private val ImageAreaBottomSpace = 14.dp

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
internal enum class IconsType {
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
 */
@Composable
internal fun ImagePlaceholderPicker(
    modifier: Modifier = Modifier,
    icon: IconsType,
    text: String,
    enabled: Boolean = true,
    onEditImageClick: () -> Unit = {},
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
                      .testTag(EventFormTestTags.IMAGE_LOADING),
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
 * @param isSaving Whether the image cannot be changed (the form is saving, or the app is offline):
 *   the image and its button are then disabled.
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
internal fun ImageViewer(
    url: String,
    modifier: Modifier = Modifier,
    isSaving: Boolean = false,
    onEditImageClick: () -> Unit = {},
    onDeleteImageClick: () -> Unit = {},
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
          modifier = Modifier.fillMaxWidth().testTag(EventFormTestTags.IMAGE_PREVIEW),
      )
    }
    IconButton(
        onClick = onDeleteImageClick,
        enabled = !isSaving,
        modifier =
            Modifier.align(Alignment.BottomEnd)
                .padding(DeleteButtonPadding)
                .size(DeleteButtonSize)
                .testTag(EventFormTestTags.DELETE_IMAGE_BUTTON),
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

/**
 * The image area at the top of an event form: the image with its delete button, or the card to add
 * one, then the space before the fields.
 *
 * @param imageUrl The image of the form, or null without one.
 * @param isSaving Whether the form is saving: the image area is then disabled. It is disabled
 *   offline too, since an image cannot be uploaded or deleted without a connection.
 * @param onPickImage Opens the image picker.
 * @param onDeleteImage Asks to delete the image.
 */
@Composable
internal fun EventFormImage(
    imageUrl: String?,
    isSaving: Boolean,
    onPickImage: () -> Unit,
    onDeleteImage: () -> Unit,
) {
  // Offline, the image is locked as while saving: choosing one uploads it, and removing one
  // deletes it from the storage (at once when creating, on save when editing).
  val locked = isSaving || !LocalIsOnline.current
  if (imageUrl.isNullOrEmpty()) {
    ImagePlaceholderPicker(
        modifier =
            Modifier.padding(top = ImageAreaTopPadding)
                .testTag(EventFormTestTags.IMAGE_SELECT_BUTTON),
        icon = IconsType.CAM,
        text = stringResource(R.string.create_event_image_add),
        enabled = !locked,
        onEditImageClick = onPickImage,
    )
  } else {
    ImageViewer(
        url = imageUrl,
        onEditImageClick = onPickImage,
        onDeleteImageClick = onDeleteImage,
        isSaving = locked,
    )
  }
  Spacer(modifier = Modifier.height(ImageAreaBottomSpace))
}

/** Asks the user to confirm before the image of an event form is deleted. */
@Composable
internal fun EventFormDeleteImageDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
  FestivarConfirmDialog(
      title = stringResource(R.string.create_event_delete_image_title),
      message = stringResource(R.string.create_event_delete_image_message),
      confirmText = stringResource(R.string.create_event_image_del),
      dismissText = stringResource(R.string.create_event_delete_image_cancel),
      onConfirm = onConfirm,
      onDismiss = onDismiss,
      modifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_DIALOG),
      confirmModifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_CONFIRM_BUTTON),
      dismissModifier = Modifier.testTag(EventFormTestTags.DELETE_IMAGE_DISMISS_BUTTON),
  )
}

/**
 * The image picker of an event form: the image the user picks goes to [viewModel].
 *
 * @param launchPhotoPicker Opens the picker in tests instead of the system one, or null.
 * @return What opens the picker for a type of file, such as [EVENT_IMAGE_MIME_TYPE].
 */
@Composable
internal fun rememberEventImagePicker(
    viewModel: EventFormViewModel<*>,
    launchPhotoPicker: ((String) -> Unit)?,
): (String) -> Unit {
  val context = LocalContext.current
  val photoPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.updateImage(it, context.contentResolver, context.cacheDir) }
      }
  return launchPhotoPicker ?: { mimeType -> photoPicker.launch(mimeType) }
}
