package com.android.festivar.ui.event

// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import com.android.festivar.model.images.ImageStorage
import com.android.festivar.ui.event.create.CreateEventUIState
import com.android.festivar.ui.event.edit.EditEventUIState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
}
