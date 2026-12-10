// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.map.area.SITE_AREA_NAME_MAX_LENGTH
import com.android.festivar.model.map.area.SiteArea
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArAreaPickerTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val hall = SiteArea("hall", "e", "Main hall")
  private val yard = SiteArea("yard", "e", "Courtyard")

  private fun placed(id: String, areaId: String?) =
      PlacedObject(
          id,
          "e",
          id,
          PlacedObjectKind.STAGE,
          LocalPosition(0.0, 0.0),
          2.0,
          2.0,
          1.0,
          0.0,
          areaId = areaId,
      )

  /** An editor in the hall, which has two objects, with the courtyard beside it. */
  private val editor =
      ArUiState(
          areas = listOf(yard, hall),
          selectedAreaId = "hall",
          canEditLayout = true,
          eventObjects = listOf(placed("bar", "hall"), placed("dj", "hall"), placed("tent", null)),
      )

  private val chosen = mutableListOf<String?>()
  private val created = mutableListOf<String>()
  private val renamed = mutableListOf<Pair<String, String>>()
  private val deleted = mutableListOf<String>()
  private var removedShown = 0

  private val actions =
      ArAreaActions(
          onAreaChosen = { chosen += it },
          onAreaCreated = { created += it },
          onAreaRenamed = { id, name -> renamed += id to name },
          onAreaDeleted = { deleted += it },
          onAreaRemovedShown = { removedShown++ },
      )

  private fun setContent(state: ArUiState) {
    composeTestRule.setContent { AppTheme { ArAreaPicker(state, actions) } }
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  /** The text tagged [tag], which a clickable pill or a text field merges into itself. */
  private fun inner(tag: String) = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)

  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

  /** Breaks if the pill does not name the area shown, or is not read out as a way to change it. */
  @Test
  fun thePillNamesTheAreaShown() {
    setContent(editor)

    inner(ArAreaTestTags.CURRENT).assertTextEquals("Main hall")
    node(ArAreaTestTags.PICKER)
        .assertContentDescriptionEquals(text(R.string.ar_area_picker, "Main hall"))
  }

  /** Breaks if the default area has no name of its own on the pill. */
  @Test
  fun thePillNamesTheDefaultArea() {
    setContent(editor.copy(selectedAreaId = null))

    inner(ArAreaTestTags.CURRENT).assertTextEquals(text(R.string.ar_area_default))
  }

  /** Breaks if the list leaves out the default area or an area, or a choice chooses another one. */
  @Test
  fun theListOffersTheDefaultAreaAndEachAreaAndChoosesOne() {
    setContent(editor)

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.DEFAULT).assertIsDisplayed()
    node(ArAreaTestTags.area("hall")).assertIsDisplayed()
    node(ArAreaTestTags.area("yard")).performClick()
    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.DEFAULT).performClick()

    assertEquals(listOf("yard", null), chosen)
  }

  /**
   * Breaks if a user who may not edit the layout is offered to create, rename or delete an area: a
   * viewer only chooses.
   */
  @Test
  fun aViewerOnlyChooses() {
    setContent(editor.copy(canEditLayout = false))

    node(ArAreaTestTags.PICKER).performClick()

    node(ArAreaTestTags.area("hall")).assertIsDisplayed()
    node(ArAreaTestTags.NEW).assertDoesNotExist()
    node(ArAreaTestTags.rename("hall")).assertDoesNotExist()
    node(ArAreaTestTags.delete("hall")).assertDoesNotExist()
  }

  /** Breaks if a viewer of an event without areas gets a list with nothing to choose. */
  @Test
  fun aViewerWithoutAreasSeesNoPicker() {
    setContent(ArUiState())

    node(ArAreaTestTags.PICKER).assertDoesNotExist()
  }

  /** Breaks if an editor of an event without areas cannot create the first one. */
  @Test
  fun anEditorWithoutAreasCanCreateTheFirst() {
    setContent(ArUiState(canEditLayout = true))

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.NEW).performClick()
    node(ArAreaTestTags.NAME).performTextInput("Garden")
    node(ArAreaTestTags.NAME_CONFIRM).performClick()

    assertEquals(listOf("Garden"), created)
  }

  /** Breaks if a blank name is accepted, or refused without its message. */
  @Test
  fun aBlankNameIsRefusedWithItsMessage() {
    setContent(editor)

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.NEW).performClick()
    node(ArAreaTestTags.NAME).performTextInput("   ")
    node(ArAreaTestTags.NAME_CONFIRM).performClick()

    inner(ArAreaTestTags.NAME_ERROR).assertTextEquals(text(R.string.ar_area_name_blank))
    assertTrue(created.isEmpty())
  }

  /** Breaks if a name taken by another area is accepted, or refused without its message. */
  @Test
  fun aTakenNameIsRefusedWithItsMessage() {
    setContent(editor)

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.NEW).performClick()
    node(ArAreaTestTags.NAME).performTextInput(" courtyard ")
    node(ArAreaTestTags.NAME_CONFIRM).performClick()

    inner(ArAreaTestTags.NAME_ERROR).assertTextEquals(text(R.string.ar_area_name_taken))
    assertTrue(created.isEmpty())
  }

  /** Breaks if a name can grow past the longest name an area may have. */
  @Test
  fun aNameIsCutAtTheLongestAnAreaMayHave() {
    setContent(editor)

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.NEW).performClick()
    node(ArAreaTestTags.NAME).performTextInput("a".repeat(SITE_AREA_NAME_MAX_LENGTH + 5))
    node(ArAreaTestTags.NAME_CONFIRM).performClick()

    assertEquals(listOf("a".repeat(SITE_AREA_NAME_MAX_LENGTH)), created)
  }

  /**
   * Breaks if renaming does not start from the current name, renames another area, or refuses the
   * area its own name.
   */
  @Test
  fun renamingStartsFromTheNameAndRenamesThatArea() {
    setContent(editor)

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.rename("hall")).performClick()
    node(ArAreaTestTags.NAME).assert(hasText("Main hall"))
    node(ArAreaTestTags.NAME).performTextClearance()
    node(ArAreaTestTags.NAME).performTextInput("MAIN HALL")
    node(ArAreaTestTags.NAME_CONFIRM).performClick()

    assertEquals(listOf("hall" to "MAIN HALL"), renamed)
  }

  /**
   * Breaks if the deletion of an area does not say how many objects go with it, or deletes without
   * the confirmation, or another area.
   */
  @Test
  fun deletingAnAreaSaysHowManyObjectsGoWithItAndAsksFirst() {
    setContent(editor)

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.delete("hall")).performClick()
    composeTestRule
        .onNodeWithText(context.resources.getQuantityString(R.plurals.ar_area_delete_objects, 2, 2))
        .assertIsDisplayed()
    node(ArAreaTestTags.DELETE_DISMISS).performClick()
    assertTrue(deleted.isEmpty())
    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.delete("hall")).performClick()
    node(ArAreaTestTags.DELETE_CONFIRM).performClick()

    assertEquals(listOf("hall"), deleted)
  }

  /** Breaks if an area without objects is said to take objects with it. */
  @Test
  fun deletingAnEmptyAreaSaysItHasNoObjects() {
    setContent(editor)

    node(ArAreaTestTags.PICKER).performClick()
    node(ArAreaTestTags.delete("yard")).performClick()

    composeTestRule.onNodeWithText(text(R.string.ar_area_delete_empty)).assertIsDisplayed()
  }

  /** Breaks if the area shown deleted elsewhere is not said, or the screen is told so too early. */
  @Test
  fun anAreaRemovedIsSaidThenMarkedShown() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(editor.copy(selectedAreaId = null, areaRemoved = true))

    node(ArAreaTestTags.REMOVED).assertTextEquals(text(R.string.ar_area_removed))
    assertEquals(0, removedShown)
    composeTestRule.mainClock.advanceTimeBy(CHANGE_SHOWN_MILLIS + 100)
    composeTestRule.waitForIdle()

    assertEquals(1, removedShown)
  }

  // The previews.

  /** Breaks if the preview of the pill no longer builds. */
  @Test
  fun thePickerPreviewRenders() {
    composeTestRule.setContent { ArAreaPickerPreview() }
    node(ArAreaTestTags.PICKER).assertIsDisplayed()
  }

  /** Breaks if the preview of an area deleted elsewhere no longer builds. */
  @Test
  fun theRemovedPreviewRenders() {
    composeTestRule.setContent { ArAreaRemovedPreview() }
    node(ArAreaTestTags.REMOVED).assertIsDisplayed()
  }

  /** Breaks if the preview of the name dialog no longer builds. */
  @Test
  fun theNameDialogPreviewRenders() {
    composeTestRule.setContent { ArAreaNameDialogPreview() }
    node(ArAreaTestTags.NAME).assertIsDisplayed()
  }

  /** Breaks if the preview of the question before a delete no longer builds. */
  @Test
  fun theDeleteDialogPreviewRenders() {
    composeTestRule.setContent { ArAreaDeleteDialogPreview() }
    node(ArAreaTestTags.DELETE_CONFIRM).assertIsDisplayed()
  }
}
