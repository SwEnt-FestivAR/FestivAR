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
import com.android.festivar.ui.event.create.CreateEventUIState
import com.android.festivar.ui.event.edit.EditEventUIState
import com.android.festivar.ui.profile.isProfilePictureTooLarge
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val LOG_TAG = "EventImageHandler"

/**
 * Handles photo picker selection, temporary file management, uploading to [ImageStorage], and image
 * deletion flow for event forms.
 *
 * @param uploadTimeoutMs The time an upload may take, in milliseconds. A longer upload fails like a
 *   refused one. `null` (the default, used by the edit form) sets no limit.
 */
class EventImageHandler(
    private val imageStorage: ImageStorage,
    private val ioDispatcher: CoroutineDispatcher,
    private val uploadTimeoutMs: Long? = null,
) {

  private fun <S> shouldDeferDeletion(state: S): Boolean = state is EditEventUIState

  /** Opens the delete image confirmation dialog if an image is present. */
  fun <S> requestDeleteImage(
      currentState: S,
      updateState: ((S) -> S) -> Unit,
  ) {
    if (!hasImage(currentState)) return
    updateState { setShowDeleteImageConfirmation(it, true) }
  }

  /** Closes the delete image confirmation dialog without deleting the image. */
  fun <S> cancelDeleteImage(updateState: ((S) -> S) -> Unit) {
    updateState { setShowDeleteImageConfirmation(it, false) }
  }

  /** Confirms deleting the image from storage and removes it from the form state. */
  fun <S> confirmDeleteImage(
      currentState: S,
      coroutineScope: CoroutineScope,
      updateState: ((S) -> S) -> Unit,
  ) {
    val imageUrl = getImageUrl(currentState)
    updateState { setImageUrlNull(it) }
    if (!shouldDeferDeletion(currentState) && !imageUrl.isNullOrEmpty()) {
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
  fun <S> updateImage(
      uri: Uri,
      contentResolver: ContentResolver,
      cacheDir: File,
      currentState: S,
      coroutineScope: CoroutineScope,
      @StringRes saveErrorResId: Int,
      updateState: ((S) -> S) -> Unit,
  ) {
    if (isSaving(currentState)) return
    val currentImageUrl = getImageUrl(currentState)
    updateState { setSavingState(it, true, null) }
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
          updateState { setSavingState(it, false, R.string.profile_picture_too_large) }
        } else {
          temporaryFile = storedImage.file
          saveImage(
              storedImage = storedImage,
              oldImageUrl = currentImageUrl,
              saveErrorResId = saveErrorResId,
              currentState = currentState,
              updateState = updateState,
              setImageUrlState = ::setImageUrlState,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Unable to read selected image", e)
        updateState { setSavingState(it, false, saveErrorResId) }
      } finally {
        temporaryFile?.let { file ->
          withContext(NonCancellable + ioDispatcher) { deleteTemporaryImage(file) }
        }
      }
    }
  }

  private suspend fun <S> saveImage(
      storedImage: StoredImage,
      oldImageUrl: String?,
      @StringRes saveErrorResId: Int,
      currentState: S,
      updateState: ((S) -> S) -> Unit,
      setImageUrlState: (S, String?, Boolean, Int?) -> S,
  ) {
    var newImageUrl: String? = null
    try {
      newImageUrl = upload(storedImage)
      updateState { setImageUrlState(it, newImageUrl, false, null) }
      if (!shouldDeferDeletion(currentState)) {
        deleteOldImageIfNeeded(
            oldImageUrl,
            newImageUrl,
            saveErrorResId,
            updateState,
            setImageUrlState,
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
      updateState { setImageUrlState(it, null, false, saveErrorResId) }
    }
  }

  /** Uploads [storedImage], within [uploadTimeoutMs] when there is one. */
  private suspend fun upload(storedImage: StoredImage): String {
    val limit = uploadTimeoutMs ?: return imageStorage.upload(storedImage, "events")
    return withTimeoutOrNull(limit) { imageStorage.upload(storedImage, "events") }
        ?: throw IOException("The image upload took longer than $limit ms.")
  }

  private suspend fun <S> deleteOldImageIfNeeded(
      oldImageUrl: String?,
      newImageUrl: String,
      @StringRes saveErrorResId: Int,
      updateState: ((S) -> S) -> Unit,
      setImageUrlState: (S, String?, Boolean, Int?) -> S,
  ) {
    if (oldImageUrl.isNullOrBlank() || oldImageUrl == newImageUrl) return
    try {
      imageStorage.delete(oldImageUrl)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Error deleting old event image", e)
      updateState { setImageUrlState(it, newImageUrl, false, saveErrorResId) }
    }
  }

  @Suppress("UNCHECKED_CAST")
  fun <S> setImageUrl(state: S, url: String?): S {
    return when (state) {
      is CreateEventUIState -> state.copy(imageUrl = url) as S
      is EditEventUIState -> state.copy(imageUrl = url) as S
      else -> state
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun <S> setImageUrlNull(state: S): S {
    return when (state) {
      is CreateEventUIState -> state.copy(imageUrl = null, showDeleteImageConfirmation = false) as S
      is EditEventUIState -> state.copy(imageUrl = null, showDeleteImageConfirmation = false) as S
      else -> state
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun <S> setSavingState(state: S, saving: Boolean, err: Int?): S {
    return when (state) {
      is CreateEventUIState -> state.copy(isSaving = saving, errorMsg = err) as S
      is EditEventUIState -> state.copy(isSaving = saving, errorMsg = err) as S
      else -> state
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun <S> setImageUrlState(state: S, url: String?, saving: Boolean, err: Int?): S {
    return when (state) {
      is CreateEventUIState -> state.copy(imageUrl = url, isSaving = saving, errorMsg = err) as S
      is EditEventUIState -> state.copy(imageUrl = url, isSaving = saving, errorMsg = err) as S
      else -> state
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun <S> setShowDeleteImageConfirmation(state: S, show: Boolean): S {
    return when (state) {
      is CreateEventUIState -> state.copy(showDeleteImageConfirmation = show) as S
      is EditEventUIState -> state.copy(showDeleteImageConfirmation = show) as S
      else -> state
    }
  }

  private fun <S> hasImage(state: S): Boolean {
    return when (state) {
      is CreateEventUIState -> state.hasImage
      is EditEventUIState -> state.hasImage
      else -> false
    }
  }

  private fun <S> getImageUrl(state: S): String? {
    return when (state) {
      is CreateEventUIState -> state.imageUrl
      is EditEventUIState -> state.imageUrl
      else -> null
    }
  }

  private fun <S> isSaving(state: S): Boolean {
    return when (state) {
      is CreateEventUIState -> state.isSaving
      is EditEventUIState -> state.isSaving
      else -> false
    }
  }
}
