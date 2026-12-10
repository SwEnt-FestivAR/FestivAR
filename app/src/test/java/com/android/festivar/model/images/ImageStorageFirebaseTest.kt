// Co-authored-by: Gemini
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.images

import android.net.Uri
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Tasks
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import com.google.firebase.storage.UploadTask
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImageStorageFirebaseTest {

  private lateinit var storageRef: StorageReference
  private lateinit var firebaseStorage: FirebaseStorage
  private lateinit var imageRef: StorageReference
  private lateinit var folderRef: StorageReference
  private lateinit var fileRef: StorageReference
  private lateinit var repository: ImageStorageFirebase
  private lateinit var tempFile: File
  private lateinit var storedImage: StoredImage

  @Before
  fun setUp() {
    storageRef = mockk()
    firebaseStorage = mockk()
    imageRef = mockk()
    folderRef = mockk()
    fileRef = mockk()

    tempFile = File.createTempFile("test_image", ".png")
    storedImage = StoredImage(tempFile)

    every { storageRef.storage } returns firebaseStorage
    every { storageRef.child("image") } returns imageRef
    every { imageRef.child("profile") } returns folderRef
    every { imageRef.child(any()) } returns folderRef
    every { folderRef.child(any()) } returns fileRef
    every { fileRef.child(any()) } returns fileRef
    every { firebaseStorage.getReferenceFromUrl(any()) } returns fileRef
    every { fileRef.putFile(any()) } returns mockk(relaxed = true)
    every { fileRef.putFile(any(), any()) } returns mockk(relaxed = true)

    repository = ImageStorageFirebase(storageRef)
  }

  /** Breaks if getNewUid returns an empty id or the same id twice. */
  @Test
  fun getNewUid_generatesUniqueId() {
    val uid1 = repository.getNewUid()
    val uid2 = repository.getNewUid()
    assertNotNull(uid1)
    assertNotNull(uid2)
    assertTrue(uid1.isNotEmpty())
    assertTrue(uid2.isNotEmpty())
    assertNotEquals(uid1, uid2)
  }

  /**
   * Breaks if upload no longer puts the image under the given folder or does not return its
   * download URL.
   */
  @Test
  fun upload_success() = runTest {
    val expectedUrl =
        "https://firebasestorage.googleapis.com/v0/b/bucket/o/image%2Fprofile%2F12345.png?alt=media"
    val uploadTask: UploadTask = mockk()
    every { uploadTask.isComplete } returns true
    every { uploadTask.isCanceled } returns false
    every { uploadTask.isSuccessful } returns true
    every { uploadTask.result } returns mockk()
    every { uploadTask.exception } returns null

    every { fileRef.putFile(storedImage.uri, any()) } returns uploadTask
    every { fileRef.downloadUrl } returns Tasks.forResult(Uri.parse(expectedUrl))

    val url = repository.upload(storedImage, "profile")

    assertEquals(expectedUrl, url)
    verify { imageRef.child("profile") }
    verify { fileRef.putFile(storedImage.uri, any()) }
  }

  /** Breaks if a failed upload is not reported as an IOException. */
  @Test
  fun upload_failure_throwsIOException() {
    val uploadTask: UploadTask = mockk()
    every { uploadTask.isComplete } returns true
    every { uploadTask.isCanceled } returns false
    every { uploadTask.isSuccessful } returns false
    every { uploadTask.exception } returns RuntimeException("Network error")

    every { fileRef.putFile(any(), any()) } returns uploadTask

    assertThrows(IOException::class.java) {
      runBlocking { repository.upload(storedImage, "profile") }
    }
  }

  /** Breaks if an upload that returns a blank download URL is accepted instead of refused. */
  @Test
  fun upload_blankUrlReturned_throwsIOException() {
    val uploadTask: UploadTask = mockk()
    every { uploadTask.isComplete } returns true
    every { uploadTask.isCanceled } returns false
    every { uploadTask.isSuccessful } returns true
    every { uploadTask.result } returns mockk()
    every { uploadTask.exception } returns null

    every { fileRef.putFile(any(), any()) } returns uploadTask
    every { fileRef.downloadUrl } returns Tasks.forResult(Uri.parse(""))

    val exception =
        assertThrows(IOException::class.java) {
          runBlocking { repository.upload(storedImage, "profile") }
        }
    assertEquals("Image upload did not return a valid download URL.", exception.message)
  }

  /** Breaks if a cancelled upload is wrapped in another exception instead of being rethrown. */
  @Test
  fun upload_cancellation_propagatesCancellationException() {
    val uploadTask: UploadTask = mockk()
    every { uploadTask.isComplete } returns true
    every { uploadTask.isCanceled } returns true
    every { uploadTask.isSuccessful } returns false
    every { uploadTask.exception } returns CancellationException("Upload cancelled")

    every { uploadTask.cancel() } returns true
    every { fileRef.putFile(any(), any()) } returns uploadTask

    assertThrows(CancellationException::class.java) {
      runBlocking { repository.upload(storedImage, "profile") }
    }
  }

  /**
   * Breaks if an upload whose coroutine is cancelled, by a timeout or by leaving the form, keeps
   * running in Firebase Storage instead of being cancelled.
   */
  @Test
  fun upload_coroutineCancelledWhileInFlight_cancelsUploadTask() = runTest {
    val uploadTask: UploadTask = mockk()
    every { uploadTask.isComplete } returns false
    every {
      uploadTask.addOnCompleteListener(
          any<Executor>(),
          any<OnCompleteListener<UploadTask.TaskSnapshot>>(),
      )
    } returns uploadTask
    every { uploadTask.cancel() } returns true
    every { fileRef.putFile(any(), any()) } returns uploadTask

    val url = withTimeoutOrNull(1_000) { repository.upload(storedImage, "events") }

    assertNull(url)
    verify { uploadTask.cancel() }
  }

  /** Breaks if delete no longer deletes the file that the download URL points to. */
  @Test
  fun delete_success() = runTest {
    val imageUrl =
        "https://firebasestorage.googleapis.com/v0/b/bucket/o/image%2Fprofile%2F12345.png?alt=media"
    every { fileRef.delete() } returns Tasks.forResult(null)

    repository.delete(imageUrl)

    verify { firebaseStorage.getReferenceFromUrl(imageUrl) }
    verify { fileRef.delete() }
  }

  /**
   * Breaks if an emulator URL that Firebase cannot resolve is no longer deleted through the path it
   * contains.
   */
  @Test
  fun delete_emulatorUrl_success() = runTest {
    val emulatorUrl = "http://10.0.2.2:9199/v0/b/bucket/o/image%2Fprofile%2F12345.png?alt=media"
    every { firebaseStorage.getReferenceFromUrl(emulatorUrl) } throws
        IllegalArgumentException("Invalid URL")
    every { firebaseStorage.reference } returns storageRef
    every { storageRef.child("image/profile/12345.png") } returns fileRef
    every { fileRef.delete() } returns Tasks.forResult(null)

    repository.delete(emulatorUrl)

    verify { firebaseStorage.getReferenceFromUrl(emulatorUrl) }
    verify { storageRef.child("image/profile/12345.png") }
    verify { fileRef.delete() }
  }

  /** Breaks if deleting a URL that is not a storage URL is not reported as an IOException. */
  @Test
  fun delete_invalidUrl_throwsIOException() = runTest {
    val invalidUrl = "https://example.com/image.png"
    every { firebaseStorage.getReferenceFromUrl(invalidUrl) } throws
        IllegalArgumentException("Invalid URL")

    assertThrows(IOException::class.java) { runBlocking { repository.delete(invalidUrl) } }
  }

  /** Breaks if deleting an empty or blank URL calls Firebase instead of doing nothing. */
  @Test
  fun delete_blankUrl_doesNothing() = runTest {
    repository.delete("")
    repository.delete("   ")

    verify(exactly = 0) { firebaseStorage.getReferenceFromUrl(any()) }
  }

  /** Breaks if deleting a file that no longer exists throws instead of succeeding quietly. */
  @Test
  fun delete_notFound_doesNotThrow() = runTest {
    val imageUrl =
        "https://firebasestorage.googleapis.com/v0/b/bucket/o/image%2Fprofile%2F12345.png?alt=media"
    val notFoundException = mockk<StorageException>()
    every { notFoundException.errorCode } returns StorageException.ERROR_OBJECT_NOT_FOUND
    every { fileRef.delete() } returns Tasks.forException(notFoundException)

    repository.delete(imageUrl)

    verify { fileRef.delete() }
  }

  /** Breaks if a failed delete is not reported as an IOException. */
  @Test
  fun delete_failure_throwsIOException() {
    val imageUrl =
        "https://firebasestorage.googleapis.com/v0/b/bucket/o/image%2Fprofile%2F12345.png?alt=media"
    every { fileRef.delete() } returns Tasks.forException(RuntimeException("Error"))

    assertThrows(IOException::class.java) { runBlocking { repository.delete(imageUrl) } }
  }

  /** Breaks if a cancelled delete is wrapped in another exception instead of being rethrown. */
  @Test
  fun delete_cancellation_propagatesCancellationException() {
    val imageUrl =
        "https://firebasestorage.googleapis.com/v0/b/bucket/o/image%2Fprofile%2F12345.png?alt=media"
    every { fileRef.delete() } returns Tasks.forException(CancellationException("Cancelled"))

    assertThrows(CancellationException::class.java) { runBlocking { repository.delete(imageUrl) } }
  }

  /**
   * Breaks if uploading a file without extension and without a mime type fails instead of falling
   * back to png, or does not return its download URL.
   */
  @Test
  fun upload_fileWithoutExtensionAndNullMimeType_usesPngDefaults() = runTest {
    val fileNoExt = File.createTempFile("test_no_ext", "")
    val image = StoredImage(fileNoExt, mimeType = null)
    val uploadTask: UploadTask = mockk()
    every { uploadTask.isComplete } returns true
    every { uploadTask.isCanceled } returns false
    every { uploadTask.isSuccessful } returns true
    every { uploadTask.result } returns mockk()
    every { uploadTask.exception } returns null

    every { fileRef.putFile(image.uri, any()) } returns uploadTask
    every { fileRef.downloadUrl } returns Tasks.forResult(Uri.parse("https://example.com/img.png"))

    val url = repository.upload(image, "/profile/")
    assertEquals("https://example.com/img.png", url)
    fileNoExt.delete()
  }

  /**
   * Breaks if deleting an emulator URL whose path is not under the image folder is not refused with
   * an IOException.
   */
  @Test
  fun delete_emulatorUrlNotStartingWithImage_throwsIOException() = runTest {
    val badUrl = "http://10.0.2.2:9199/v0/b/bucket/o/notimage%2Ffile.png?alt=media"
    every { firebaseStorage.getReferenceFromUrl(badUrl) } throws
        IllegalArgumentException("Invalid URL")

    assertThrows(IOException::class.java) { runBlocking { repository.delete(badUrl) } }
  }

  /**
   * Breaks if a storage failure other than a missing file, such as an exceeded quota, is not
   * reported as an IOException.
   */
  @Test
  fun delete_otherStorageException_throwsIOException() = runTest {
    val imageUrl =
        "https://firebasestorage.googleapis.com/v0/b/bucket/o/image%2Fprofile%2F12345.png?alt=media"
    val otherStorageException = mockk<StorageException>()
    every { otherStorageException.errorCode } returns StorageException.ERROR_QUOTA_EXCEEDED
    every { fileRef.delete() } returns Tasks.forException(otherStorageException)

    assertThrows(IOException::class.java) { runBlocking { repository.delete(imageUrl) } }
  }
}
