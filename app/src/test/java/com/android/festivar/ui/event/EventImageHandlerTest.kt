package com.android.festivar.ui.event

// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import com.android.festivar.model.images.ImageStorage
import com.android.festivar.ui.event.create.CreateEventUIState
import com.android.festivar.ui.event.edit.EditEventUIState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EventImageHandlerTest {

  private lateinit var imageStorage: ImageStorage
  private val testDispatcher = UnconfinedTestDispatcher()
  private lateinit var imageHandler: EventImageHandler

  @Before
  fun setUp() {
    imageStorage = mockk(relaxed = true)
    imageHandler = EventImageHandler(imageStorage, testDispatcher)
  }

  /** Breaks if requestDeleteImage does not show delete confirmation when image is present. */
  @Test
  fun requestDeleteImageShowsConfirmationWhenImagePresent() {
    var state = CreateEventUIState(imageUrl = "https://example.com/image.png")
    imageHandler.requestDeleteImage(state) { update -> state = update(state) }
    assertTrue(state.showDeleteImageConfirmation)
  }

  /** Breaks if requestDeleteImage shows delete confirmation when no image is present. */
  @Test
  fun requestDeleteImageDoesNothingWhenNoImage() {
    var state = CreateEventUIState(imageUrl = null)
    imageHandler.requestDeleteImage(state) { update -> state = update(state) }
    assertFalse(state.showDeleteImageConfirmation)
  }

  /** Breaks if cancelDeleteImage does not hide delete confirmation. */
  @Test
  fun cancelDeleteImageHidesConfirmation() {
    var state = CreateEventUIState(showDeleteImageConfirmation = true)
    imageHandler.cancelDeleteImage<CreateEventUIState> { update -> state = update(state) }
    assertFalse(state.showDeleteImageConfirmation)
  }

  /**
   * Breaks if confirming the deletion on the edit form does not clear the image and close the
   * dialog, or deletes the image from the storage before the event is saved.
   */
  @Test
  fun confirmDeleteImageClearsUrlWithoutImmediateStorageDeletion() = runTest {
    var state =
        EditEventUIState(
            imageUrl = "https://example.com/image.png",
            showDeleteImageConfirmation = true,
        )

    imageHandler.confirmDeleteImage(state, this) { update -> state = update(state) }

    assertNull(state.imageUrl)
    assertFalse(state.showDeleteImageConfirmation)
    coVerify(exactly = 0) { imageStorage.delete(any()) }
  }

  /**
   * Breaks if confirming the deletion on the create form does not clear the image, close the dialog
   * and delete the image from the storage.
   */
  @Test
  fun confirmDeleteImageDeletesFromStorageForCreateState() = runTest {
    var state =
        CreateEventUIState(
            imageUrl = "https://example.com/image.png",
            showDeleteImageConfirmation = true,
        )
    coEvery { imageStorage.delete(any()) } returns Unit

    imageHandler.confirmDeleteImage(state, this) { update -> state = update(state) }

    assertNull(state.imageUrl)
    assertFalse(state.showDeleteImageConfirmation)
    coVerify { imageStorage.delete("https://example.com/image.png") }
  }

  /** Breaks if deleteTemporaryImage does not delete existing file. */
  @Test
  fun deleteTemporaryFileDeletesFile() {
    val tempFile = File.createTempFile("test", ".tmp")
    assertTrue(tempFile.exists())
    imageHandler.deleteTemporaryImage(tempFile)
    assertFalse(tempFile.exists())
  }

  /** Breaks if a new image is read while the form is already saving. */
  @Test
  fun updateImageIgnoresSavingState() = runTest {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    var state = CreateEventUIState(isSaving = true)

    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        state,
        this,
        1,
    ) { update ->
      state = update(state)
    }

    verify(exactly = 0) { resolver.openInputStream(any()) }
  }

  /**
   * Breaks if an uploaded image is not set on the create form, or the form stays saving or shows an
   * error.
   */
  @Test
  fun updateImageUploadsAndUpdatesCreateState() = runTest {
    coEvery { imageStorage.delete("https://example.com/old.png") } returns Unit

    val state = replaceOldImageWithNewOne()

    assertEquals("https://example.com/new.png", state.imageUrl)
    assertFalse(state.isSaving)
    assertNull(state.errorMsg)
  }

  /**
   * Breaks if a failed delete of the replaced image shows the image error or drops or deletes the
   * new image that was added.
   */
  @Test
  fun oldImageDeleteFailureKeepsTheNewImageWithoutError() = runTest {
    coEvery { imageStorage.delete("https://example.com/old.png") } throws IOException("offline")

    val state = replaceOldImageWithNewOne()

    assertEquals("https://example.com/new.png", state.imageUrl)
    assertNull(state.errorMsg)
    assertFalse(state.isSaving)
    coVerify { imageStorage.delete("https://example.com/old.png") }
    coVerify(exactly = 0) { imageStorage.delete("https://example.com/new.png") }
  }

  /** Replaces the old image of a create form with an upload that returns the new one. */
  private fun TestScope.replaceOldImageWithNewOne(): CreateEventUIState {
    val cacheDir = File(requireNotNull(System.getProperty("java.io.tmpdir")))
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns
        ByteArrayInputStream("image bytes".toByteArray())
    coEvery { imageStorage.upload(any(), "events") } returns "https://example.com/new.png"
    var state = CreateEventUIState(imageUrl = "https://example.com/old.png")

    imageHandler.updateImage(uri, resolver, cacheDir, state, this, 1) { update ->
      state = update(state)
    }

    advanceUntilIdle()
    return state
  }

  /**
   * Breaks if an upload longer than the handler's time limit keeps the form saving instead of
   * showing the error, or a handler built without a limit, as the edit form does, cuts a slow
   * upload short.
   */
  @Test
  fun uploadIsCutAtTheTimeLimitAndUnlimitedByDefault() = runTest {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } answers { ByteArrayInputStream("bytes".toByteArray()) }
    val cacheDir = File(requireNotNull(System.getProperty("java.io.tmpdir")))

    coEvery { imageStorage.upload(any(), "events") } coAnswers { awaitCancellation() }
    val limitedHandler = EventImageHandler(imageStorage, testDispatcher, uploadTimeoutMs = 1_000)
    var createState = CreateEventUIState()
    limitedHandler.updateImage(uri, resolver, cacheDir, createState, this, 7) { update ->
      createState = update(createState)
    }
    advanceUntilIdle()
    assertFalse(createState.isSaving)
    assertNull(createState.imageUrl)
    assertEquals(7, createState.errorMsg)

    suspend fun slowUpload(): String {
      delay(10 * 60_000L)
      return "https://example.com/slow.png"
    }
    coEvery { imageStorage.upload(any(), "events") } coAnswers { slowUpload() }
    var editState = EditEventUIState()
    imageHandler.updateImage(uri, resolver, cacheDir, editState, this, 7) { update ->
      editState = update(editState)
    }
    advanceUntilIdle()
    assertEquals("https://example.com/slow.png", editState.imageUrl)
    assertNull(editState.errorMsg)
  }

  /**
   * Breaks if an image that cannot be read leaves the form saving, or does not show the given
   * error.
   */
  @Test
  fun updateImageReportsReadFailure() = runTest {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } throws IOException("read failed")
    var state = CreateEventUIState()

    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        state,
        this,
        1,
    ) { update ->
      state = update(state)
    }

    advanceUntilIdle()
    assertFalse(state.isSaving)
    assertEquals(1, state.errorMsg)
  }

  /**
   * Breaks if an uploaded image is not set on the edit form, or a failed upload sets an image,
   * leaves the form saving or shows no error.
   */
  @Test
  fun updateImageUpdatesEditStateAndHandlesUploadFailure() = runTest {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns
        ByteArrayInputStream("image bytes".toByteArray())
    coEvery { imageStorage.upload(any(), "events") } returns "https://example.com/edit.png"
    var state = EditEventUIState(imageUrl = "https://example.com/old.png")

    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        state,
        this,
        1,
    ) { update ->
      state = update(state)
    }

    advanceUntilIdle()
    assertEquals("https://example.com/edit.png", state.imageUrl)
    assertFalse(state.isSaving)

    coEvery { imageStorage.upload(any(), "events") } throws IOException("upload failed")
    var failedState = EditEventUIState()
    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        failedState,
        this,
        1,
    ) { update ->
      failedState = update(failedState)
    }
    advanceUntilIdle()
    assertFalse(failedState.isSaving)
    assertNull(failedState.imageUrl)
    assertEquals(1, failedState.errorMsg)
  }

  /** Breaks if image upload cancellation is converted into a save error. */
  @Test
  fun updateImagePropagatesUploadCancellation() = runTest {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns
        ByteArrayInputStream("image bytes".toByteArray())
    coEvery { imageStorage.upload(any(), "events") } throws CancellationException("cancelled")
    var state = CreateEventUIState(imageUrl = "https://example.com/old.png")

    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        state,
        this,
        1,
    ) { update ->
      state = update(state)
    }

    advanceUntilIdle()
    assertNull(state.errorMsg)
  }

  /** Breaks if setImageUrl does not set the URL on a create or edit form. */
  @Test
  fun setImageUrlUpdatesStateCorrectly() {
    val createState = CreateEventUIState()
    val updatedCreate = imageHandler.setImageUrl(createState, "url1")
    assertEquals("url1", updatedCreate.imageUrl)

    val editState = EditEventUIState()
    val updatedEdit = imageHandler.setImageUrl(editState, "url2")
    assertEquals("url2", updatedEdit.imageUrl)
  }

  /**
   * Breaks if the deletion dialog of the edit form does not open, close on cancel, or clear the
   * image on confirm.
   */
  @Test
  fun editImageConfirmationHelpersUpdateState() = runTest {
    var state = EditEventUIState(imageUrl = "https://example.com/edit.png")

    imageHandler.requestDeleteImage(state) { update -> state = update(state) }
    assertTrue(state.showDeleteImageConfirmation)
    imageHandler.cancelDeleteImage<EditEventUIState> { update -> state = update(state) }
    assertFalse(state.showDeleteImageConfirmation)

    imageHandler.requestDeleteImage(state) { update -> state = update(state) }
    imageHandler.confirmDeleteImage(state, this) { update -> state = update(state) }
    assertNull(state.imageUrl)
    assertFalse(state.showDeleteImageConfirmation)
  }

  /**
   * Breaks if an image whose stream cannot be opened leaves the form saving, or does not show the
   * given error.
   */
  @Test
  fun updateImageRejectsMissingInputStream() = runTest {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns null
    var state = CreateEventUIState()

    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        state,
        this,
        1,
    ) { update ->
      state = update(state)
    }

    advanceUntilIdle()
    assertFalse(state.isSaving)
    assertEquals(1, state.errorMsg)
  }

  /** Breaks if updateImage accepts a selected file above the image size limit. */
  @Test
  fun updateImageRejectsOversizedImage() = runTest {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns
        ByteArrayInputStream(ByteArray(11 * 1024 * 1024))
    var state = CreateEventUIState()

    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        state,
        this,
        1,
    ) { update ->
      state = update(state)
    }

    advanceUntilIdle()
    assertFalse(state.isSaving)
    assertEquals(com.android.festivar.R.string.profile_picture_too_large, state.errorMsg)
  }

  /** Breaks if replacing the image of a new event leaves the old one in storage. */
  @Test
  fun updateImageDeletesReplacedImageForCreateState() = runTest {
    var state = CreateEventUIState(imageUrl = OLD_IMAGE_URL)
    val (uri, resolver) = selectedImage()

    imageHandler.updateImage(uri, resolver, temporaryDirectory(), state, this, 1) { update ->
      state = update(state)
    }
    advanceUntilIdle()

    coVerify { imageStorage.delete(OLD_IMAGE_URL) }
  }

  /** Breaks if replacing an image deletes the one the stored event still points to. */
  @Test
  fun updateImageKeepsReplacedImageForEditState() = runTest {
    var state = EditEventUIState(imageUrl = OLD_IMAGE_URL)
    val (uri, resolver) = selectedImage()

    imageHandler.updateImage(uri, resolver, temporaryDirectory(), state, this, 1) { update ->
      state = update(state)
    }
    advanceUntilIdle()

    assertEquals(NEW_IMAGE_URL, state.imageUrl)
    coVerify(exactly = 0) { imageStorage.delete(any()) }
  }

  /** Breaks if changing the image fields of a form state loses or ignores a field. */
  @Test
  fun withImageFieldsChangesOnlyTheImageFields() {
    val create = CreateEventUIState(name = "Concert")
    val edit = EditEventUIState(name = "Concert")

    assertEquals(
        create.copy(
            imageUrl = NEW_IMAGE_URL,
            isSaving = true,
            errorMsg = 1,
            showDeleteImageConfirmation = true,
        ),
        create.withImageFields(NEW_IMAGE_URL, true, 1, true),
    )
    assertEquals(
        edit.copy(
            imageUrl = NEW_IMAGE_URL,
            isSaving = true,
            errorMsg = 1,
            showDeleteImageConfirmation = true,
        ),
        edit.withImageFields(NEW_IMAGE_URL, true, 1, true),
    )
  }

  private fun temporaryDirectory() = File(requireNotNull(System.getProperty("java.io.tmpdir")))

  /** A readable PNG picked by the user, which the storage uploads to [NEW_IMAGE_URL]. */
  private fun selectedImage(): Pair<Uri, ContentResolver> {
    val uri = mockk<Uri>()
    val resolver = mockk<ContentResolver>()
    val mimeTypeMap = mockk<MimeTypeMap>()
    mockkStatic(MimeTypeMap::class)
    every { MimeTypeMap.getSingleton() } returns mimeTypeMap
    every { mimeTypeMap.getExtensionFromMimeType("image/png") } returns "png"
    every { resolver.getType(uri) } returns "image/png"
    every { resolver.openInputStream(uri) } returns
        ByteArrayInputStream("image bytes".toByteArray())
    coEvery { imageStorage.upload(any(), "events") } returns NEW_IMAGE_URL
    return uri to resolver
  }

  private companion object {
    const val OLD_IMAGE_URL = "https://example.com/old.png"
    const val NEW_IMAGE_URL = "https://example.com/new.png"
  }
}
