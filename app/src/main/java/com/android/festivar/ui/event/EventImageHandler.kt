package com.android.festivar.ui.event

// Co-authored-by: Gemini <noreply@google.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.StringRes
import com.android.festivar.R
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.model.images.StoredImage
import com.android.festivar.ui.profile.isProfilePictureTooLarge
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LOG_TAG = "EventImageHandler"

/**
 * Handles photo picker selection, temporary file management, uploading to [ImageStorage], and image
 * deletion flow for event forms.
 */
class EventImageHandler(
    private val imageStorage: ImageStorage,
    private val ioDispatcher: CoroutineDispatcher,
) {

  /** Opens the delete image confirmation dialog if an image is present. */
  fun <S : EventImageState<S>> requestDeleteImage(
      currentState: S,
      updateState: ((S) -> S) -> Unit,
  ) {
    if (!currentState.hasImage) return
    updateState { it.withImageFields(showDeleteImageConfirmation = true) }
  }

  /** Closes the delete image confirmation dialog without deleting the image. */
  fun <S : EventImageState<S>> cancelDeleteImage(updateState: ((S) -> S) -> Unit) {
    updateState { it.withImageFields(showDeleteImageConfirmation = false) }
  }

  /** Confirms deleting the image from storage and removes it from the form state. */
  fun <S : EventImageState<S>> confirmDeleteImage(
      currentState: S,
      coroutineScope: CoroutineScope,
      updateState: ((S) -> S) -> Unit,
  ) {
    val imageUrl = currentState.imageUrl
    updateState { it.withImageFields(imageUrl = null, showDeleteImageConfirmation = false) }
    if (!currentState.defersImageDeletion && !imageUrl.isNullOrEmpty()) {
      coroutineScope.launch(ioDispatcher) {
        withContext(NonCancellable) {
          try {
            imageStorage.delete(imageUrl)
          } catch (e: Exception) {
            Log.e(LOG_TAG, "Error deleting image", e)
          }
        }
      }
    }
  }

  /** Deletes a temporary image file from disk. */
  fun deleteTemporaryImage(file: File) {
    if (file.exists() && !file.delete()) {
      Log.w(LOG_TAG, "Could not delete temporary image ${file.path}")
    }
  }

  /** Reads selected image URI from content resolver, checks file size, and uploads to storage. */
  @OptIn(ExperimentalStdlibApi::class)
  fun <S : EventImageState<S>> updateImage(
      uri: Uri,
      contentResolver: ContentResolver,
      cacheDir: File,
      currentState: S,
      coroutineScope: CoroutineScope,
      @StringRes saveErrorResId: Int,
      updateState: ((S) -> S) -> Unit,
  ) {
    if (currentState.isSaving) return
    val currentImageUrl = currentState.imageUrl
    updateState { it.withImageFields(isSaving = true, errorMsg = null) }
    coroutineScope.launch {
      var temporaryFile: File? = null
      try {
        val extension =
            MimeTypeMap.getSingleton().getExtensionFromMimeType(contentResolver.getType(uri))
                ?: "jpg"
        val storedImage: StoredImage? =
            withContext(ioDispatcher) {
              val file = File.createTempFile("temp-event-image-", ".$extension", cacheDir)
              try {
                val input =
                    contentResolver.openInputStream(uri) ?: error("Unable to read selected image.")
                input.use { FileOutputStream(file).use { output -> input.copyTo(output) } }
                if (isProfilePictureTooLarge(file.length())) {
                  deleteTemporaryImage(file)
                  null
                } else {
                  StoredImage(file)
                }
              } catch (e: Exception) {
                deleteTemporaryImage(file)
                throw e
              }
            }
        if (storedImage == null) {
          updateState {
            it.withImageFields(isSaving = false, errorMsg = R.string.profile_picture_too_large)
          }
        } else {
          temporaryFile = storedImage.file
          saveImage(
              storedImage = storedImage,
              oldImageUrl = currentImageUrl,
              saveErrorResId = saveErrorResId,
              currentState = currentState,
              updateState = updateState,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Unable to read selected image", e)
        updateState { it.withImageFields(isSaving = false, errorMsg = saveErrorResId) }
      } finally {
        temporaryFile?.let { file ->
          withContext(NonCancellable + ioDispatcher) { deleteTemporaryImage(file) }
        }
      }
    }
  }

  private suspend fun <S : EventImageState<S>> saveImage(
      storedImage: StoredImage,
      oldImageUrl: String?,
      @StringRes saveErrorResId: Int,
      currentState: S,
      updateState: ((S) -> S) -> Unit,
  ) {
    var newImageUrl: String? = null
    try {
      newImageUrl = imageStorage.upload(storedImage, "events")
      updateState { it.withImageFields(imageUrl = newImageUrl, isSaving = false, errorMsg = null) }
      if (!currentState.defersImageDeletion) {
        deleteOldImageIfNeeded(
            oldImageUrl,
            newImageUrl,
            saveErrorResId,
            updateState,
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Error saving event image", e)
      newImageUrl?.let { uploadedUrl ->
        try {
          imageStorage.delete(uploadedUrl)
        } catch (cleanupError: Exception) {
          Log.e(LOG_TAG, "Error cleaning up event image", cleanupError)
        }
      }
      updateState {
        it.withImageFields(imageUrl = null, isSaving = false, errorMsg = saveErrorResId)
      }
    }
  }

  private suspend fun <S : EventImageState<S>> deleteOldImageIfNeeded(
      oldImageUrl: String?,
      newImageUrl: String,
      @StringRes saveErrorResId: Int,
      updateState: ((S) -> S) -> Unit,
  ) {
    if (oldImageUrl.isNullOrBlank() || oldImageUrl == newImageUrl) return
    try {
      imageStorage.delete(oldImageUrl)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Error deleting old event image", e)
      updateState {
        it.withImageFields(imageUrl = newImageUrl, isSaving = false, errorMsg = saveErrorResId)
      }
    }
  }

  /** Returns [state] with [url] as its image. */
  fun <S : EventImageState<S>> setImageUrl(state: S, url: String?): S =
      state.withImageFields(imageUrl = url)
}
