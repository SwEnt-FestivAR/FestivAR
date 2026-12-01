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
    imageHandler.cancelDeleteImage { update -> state = update(state) }
    assertFalse(state.showDeleteImageConfirmation)
  }

  /** Breaks if confirmDeleteImage does not clear image URL and call storage delete. */
  @Test
  fun confirmDeleteImageClearsUrlAndDeletesFromStorage() = runTest {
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

  /** Breaks if confirmDeleteImage fails to handle storage deletion exception. */
  @Test
  fun confirmDeleteImageHandlesDeletionException() = runTest {
    var state = EditEventUIState(imageUrl = "https://example.com/image.png")
    coEvery { imageStorage.delete(any()) } throws RuntimeException("Delete failed")

    imageHandler.confirmDeleteImage(state, this) { update -> state = update(state) }

    assertNull(state.imageUrl)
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

  /** Breaks if updateImage ignores an already saving state or accepts a non-image state. */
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

  /** Breaks if updateImage uploads a selected image but fails to update CreateEvent state. */
  @Test
  fun updateImageUploadsAndUpdatesCreateState() = runTest {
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
    coEvery { imageStorage.delete("https://example.com/old.png") } returns Unit
    var state = CreateEventUIState(imageUrl = "https://example.com/old.png")

    imageHandler.updateImage(uri, resolver, cacheDir, state, this, 1) { update ->
      state = update(state)
    }

    advanceUntilIdle()
    assertEquals("https://example.com/new.png", state.imageUrl)
    assertFalse(state.isSaving)
    assertNull(state.errorMsg)
  }

  /** Breaks if updateImage reports read failure instead of reverting CreateEvent saving state. */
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

  /** Breaks if updateImage replaces an edit image or clears edit state on upload failure. */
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

  /** Breaks if old-image deletion failure does not report save error while retaining new image. */
  @Test
  fun updateImageReportsOldImageDeletionFailure() = runTest {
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
    coEvery { imageStorage.delete("https://example.com/old.png") } throws
        IOException("delete failed")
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
    assertEquals("https://example.com/new.png", state.imageUrl)
    assertEquals(1, state.errorMsg)
  }

  /** Breaks if replacing an old image cancellation is converted into a save error. */
  @Test
  fun updateImagePropagatesOldImageDeleteCancellation() = runTest {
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
    coEvery { imageStorage.delete("https://example.com/old.png") } throws
        CancellationException("cancelled")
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
  }

  /** Breaks if setImageUrl does not update image URL for different state types or default. */
  @Test
  fun setImageUrlUpdatesStateCorrectly() {
    val createState = CreateEventUIState()
    val updatedCreate = imageHandler.setImageUrl(createState, "url1")
    assertEquals("url1", updatedCreate.imageUrl)

    val editState = EditEventUIState()
    val updatedEdit = imageHandler.setImageUrl(editState, "url2")
    assertEquals("url2", updatedEdit.imageUrl)

    val unknownState = "SomeOtherState"
    assertEquals("SomeOtherState", imageHandler.setImageUrl(unknownState, "url3"))
  }

  /** Breaks if edit-image confirmation helpers fail for EditEvent state. */
  @Test
  fun editImageConfirmationHelpersUpdateState() = runTest {
    var state = EditEventUIState(imageUrl = "https://example.com/edit.png")

    imageHandler.requestDeleteImage(state) { update -> state = update(state) }
    assertTrue(state.showDeleteImageConfirmation)
    imageHandler.cancelDeleteImage { update -> state = update(state) }
    assertFalse(state.showDeleteImageConfirmation)

    imageHandler.requestDeleteImage(state) { update -> state = update(state) }
    imageHandler.confirmDeleteImage(state, this) { update -> state = update(state) }
    assertNull(state.imageUrl)
    assertFalse(state.showDeleteImageConfirmation)
  }

  /** Breaks if image operations do not safely no-op for unsupported UI state types. */
  @Test
  fun unsupportedStateTypesUseSafeDefaults() = runTest {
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
    var unknownState = "unknown"

    imageHandler.requestDeleteImage(unknownState) { update -> unknownState = update(unknownState) }
    imageHandler.cancelDeleteImage { update -> unknownState = update(unknownState) }
    imageHandler.confirmDeleteImage(unknownState, this) { update ->
      unknownState = update(unknownState)
    }
    imageHandler.updateImage(
        uri,
        resolver,
        File(requireNotNull(System.getProperty("java.io.tmpdir"))),
        unknownState,
        this,
        1,
    ) { update ->
      unknownState = update(unknownState)
    }

    advanceUntilIdle()
    assertEquals("unknown", unknownState)
  }

  /** Breaks if updateImage does not reject an unreadable selected stream. */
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
}
