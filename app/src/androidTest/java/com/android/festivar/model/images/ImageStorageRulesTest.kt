// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.images

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.FirebaseEmulatorSetup
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks `storage.rules` against the Storage emulator for the images the app uploads through
 * [ImageStorageFirebase]: profile pictures under `image/pfp/`, event images under `image/events/`
 * and chat images under `image/chat/`.
 */
@RunWith(AndroidJUnit4::class)
class ImageStorageRulesTest {

  private lateinit var storage: ImageStorageFirebase
  private lateinit var picture: File

  @Before
  fun setUp() {
    FirebaseEmulatorSetup.configure()
    runBlocking { Firebase.auth.signInAnonymously().await() }
    picture = File.createTempFile("rules_test_", ".png")
    picture.writeBytes(ByteArray(16))
    storage = ImageStorageFirebase(Firebase.storage.reference)
  }

  @After
  fun tearDown() {
    picture.delete()
    Firebase.auth.signOut()
  }

  /** Uploads [bytes] as [contentType] to [path] straight through Storage, past the app. */
  private fun putDirectly(path: String, bytes: ByteArray, contentType: String) {
    val metadata = StorageMetadata.Builder().setContentType(contentType).build()
    runBlocking { Firebase.storage.reference.child(path).putBytes(bytes, metadata).await() }
  }

  /** The error code of the [StorageException] that [block] throws. */
  private fun refusal(block: () -> Unit): Int =
      assertThrows(StorageException::class.java, block).errorCode

  /**
   * Breaks if the Storage rules stop letting a signed-in user upload and then delete an image in
   * one of the folders the app uses: a profile picture, an event image or a chat image.
   */
  @Test
  fun aSignedInUserCanUploadAndDeleteAnImageInEachFolderOfTheApp() = runBlocking {
    for (folder in listOf("pfp", "events", "chat")) {
      val url = storage.upload(StoredImage(picture, "image/png"), folder)
      assertTrue("No download URL for $folder", url.isNotBlank())
      storage.delete(url)
    }
  }

  /** Breaks if the Storage rules let a signed-out user upload an image. */
  @Test
  fun aSignedOutUserCannotUploadAnImage() {
    Firebase.auth.signOut()

    val exception =
        assertThrows(IOException::class.java) {
          runBlocking { storage.upload(StoredImage(picture, "image/png"), "events") }
        }
    assertEquals(
        StorageException.ERROR_NOT_AUTHORIZED,
        (exception.cause as StorageException).errorCode,
    )
  }

  /** Breaks if the Storage rules accept a file that is not an image in the image folders. */
  @Test
  fun aFileThatIsNotAnImageIsRefused() {
    for (folder in listOf("pfp", "events")) {
      assertEquals(
          StorageException.ERROR_NOT_AUTHORIZED,
          refusal { putDirectly("image/$folder/note.txt", ByteArray(4), "text/plain") },
      )
    }
  }

  /** Breaks if the Storage rules accept an image over 10 MB, the limit the app checks too. */
  @Test
  fun anImageOver10MbIsRefused() {
    val tooLarge = ByteArray(10 * 1024 * 1024 + 1)
    for (folder in listOf("pfp", "events")) {
      assertEquals(
          StorageException.ERROR_NOT_AUTHORIZED,
          refusal { putDirectly("image/$folder/large.png", tooLarge, "image/png") },
      )
    }
  }
}
