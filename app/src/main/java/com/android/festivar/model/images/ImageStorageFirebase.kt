// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.images

import androidx.core.net.toUri
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageReference
import java.io.File
import java.io.IOException
import java.net.URLConnection
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/** Represents an image file ready for upload. */
data class StoredImage(val file: File, val mimeType: String? = null) {
  val fileName: String
    get() = file.name

  val uri
    get() = file.toUri()
}

/** Firebase implementation of [ImageStorage] managing image uploads, deletions, and rendering. */
class ImageStorageFirebase(private val storageRef: StorageReference) : ImageStorage {
  private val imageReference = storageRef.child("image")

  /** Generates a unique identifier string using UUID. */
  override fun getNewUid(): String {
    return UUID.randomUUID().toString()
  }

  /**
   * Uploads a [storedImage] to the specified [subFolder] in Firebase Storage and returns its
   * download URL. A cancelled upload also cancels the Firebase upload task.
   */
  override suspend fun upload(
      storedImage: StoredImage,
      subFolder: String,
  ): String {
    try {
      val extension = storedImage.file.extension.let { if (it.isNotBlank()) ".$it" else ".png" }
      val fileName = "${getNewUid()}$extension"
      val ref = imageReference.child(subFolder.trim('/')).child(fileName)
      val contentType =
          storedImage.mimeType
              ?: URLConnection.guessContentTypeFromName(storedImage.fileName)
              ?: "image/png"
      val metadata = StorageMetadata.Builder().setContentType(contentType).build()
      val uploadTask = ref.putFile(storedImage.uri, metadata)
      try {
        uploadTask.await()
      } catch (e: CancellationException) {
        // await() alone leaves the upload running: an abandoned file would land with no URL kept.
        uploadTask.cancel()
        throw e
      }
      val downloadUrl = ref.downloadUrl.await().toString()
      return downloadUrl.ifBlank {
        throw IOException("Image upload did not return a valid download URL.")
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      if (e is IOException) throw e
      throw IOException("Failed to upload image file.", e)
    }
  }

  override suspend fun delete(imageUrl: String) {
    if (imageUrl.isBlank()) return
    try {
      val ref =
          try {
            storageRef.storage.getReferenceFromUrl(imageUrl)
          } catch (_: IllegalArgumentException) {
            // getReferenceFromUrl rejects emulator URLs, so we read the object path ourselves.
            val pathPart = imageUrl.substringAfter("/o/").substringBefore("?")
            val decodedPath = withContext(IO) { android.net.Uri.decode(pathPart) }
            require(decodedPath.startsWith("image/")) { "Not an image URL: $imageUrl" }
            storageRef.storage.reference.child(decodedPath)
          }
      ref.delete().await()
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      if (e is StorageException && e.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND) {
        // Deleting a non-existent file is not an issue.
        return
      }
      throw IOException("Failed to delete image from storage.", e)
    }
  }

  /**
   * To show an image, you should use the Glide library, like this : GlideImage( model = imageUrl,
   * contentDescription = contentDescription, ) This comment can be removed when you do, it's just
   * an explanation
   */
}
