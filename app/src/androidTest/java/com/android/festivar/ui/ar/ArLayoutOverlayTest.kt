// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.festivar.R
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PLACED_OBJECT_NAME_MAX_LENGTH
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArLayoutOverlayTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun placedObject(id: String, name: String, kind: PlacedObjectKind, width: Double = 6.0) =
      PlacedObject(id, "e", name, kind, LocalPosition(0.0, 5.0), width, 4.0, 1.0, 0.0)

  private val stage = placedObject("stage", "Main stage", PlacedObjectKind.STAGE)
  private val tent = placedObject("tent", "Tent 1", PlacedObjectKind.TENT)

  /** An anchor placed with a known heading, among a stage and a tent. */
  private val placed =
      ArUiState(
          phase = ArPhase.ANCHOR_PLACED,
          objects = listOf(stage, tent),
          objectsLoaded = true,
          anchorHeadingDegrees = 0.0,
      )

  /** The ground found, before the anchor, among a stage and a tent. */
  private val anchoring = placed.copy(phase = ArPhase.PLANE_FOUND, anchorHeadingDegrees = null)

  private val toggled = mutableListOf<PlacedObjectKind>()
  private val added = mutableListOf<Pair<PlacedObjectKind, String>>()
  private var addCancels = 0
  private var deletes = 0
  private val references = mutableListOf<String?>()
  private val nudges = mutableListOf<Double>()
  private var realigns = 0
  private var realignCancels = 0
  private var changesShown = 0

  private val actions =
      ArLayoutActions(
          onKindToggled = { toggled += it },
          onAddRequested = { kind, name -> added += kind to name },
          onAddCancelled = { addCancels++ },
          onDeleteSelected = { deletes++ },
          onAnchorReferenceChosen = { references += it },
          onHeadingNudged = { nudges += it },
          onRealignRequested = { realigns++ },
          onRealignCancelled = { realignCancels++ },
          onChangeShown = { changesShown++ },
          areas = PREVIEW_AREA_ACTIONS,
      )

  private fun setContent(state: ArUiState) {
    composeTestRule.setContent { AppTheme { ArLayoutOverlay(state, actions) } }
  }

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

  // The filter chips.

  /** Breaks if a chip is shown for a kind that no object has, or none for a kind that one has. */
  @Test
  fun eachKindOfTheObjectsHasItsChip() {
    setContent(placed)

    node(ArLayoutTestTags.kindChip(PlacedObjectKind.STAGE))
        .assertIsDisplayed()
        .assert(hasText(text(R.string.ar_kind_stage)))
    node(ArLayoutTestTags.kindChip(PlacedObjectKind.TENT))
        .assert(hasText(text(R.string.ar_kind_tent)))
    node(ArLayoutTestTags.kindChip(PlacedObjectKind.TABLE)).assertDoesNotExist()
  }

  /** Breaks if a chip toggles another kind than its own, or toggles it more than once. */
  @Test
  fun aChipTogglesItsOwnKind() {
    setContent(placed)

    node(ArLayoutTestTags.kindChip(PlacedObjectKind.TENT)).performClick()

    assertEquals(listOf(PlacedObjectKind.TENT), toggled)
  }

  /** Breaks if the chip of a chosen kind does not look selected, or another one does. */
  @Test
  fun theChipOfAChosenKindIsSelected() {
    setContent(placed.copy(kindFilter = setOf(PlacedObjectKind.TENT)))

    node(ArLayoutTestTags.kindChip(PlacedObjectKind.TENT)).assertIsSelected()
    node(ArLayoutTestTags.kindChip(PlacedObjectKind.STAGE)).assertIsNotSelected()
  }

  /** Breaks if the controls stay under the message of a failure. */
  @Test
  fun aFailureDrawsNothing() {
    setContent(placed.copy(failed = true))

    node(ArLayoutTestTags.kindChip(PlacedObjectKind.STAGE)).assertDoesNotExist()
    node(ArLayoutTestTags.REALIGN).assertDoesNotExist()
  }

  // Tracking.

  /**
   * Breaks if a problem of tracking is not said with its own words: the user would not know whether
   * to slow down, find light or aim elsewhere.
   */
  @Test
  fun eachTrackingProblemIsSaidWithItsOwnWords() {
    val words =
        mapOf(
            ArTrackingProblem.MOVING_TOO_FAST to R.string.ar_tracking_too_fast,
            ArTrackingProblem.TOO_DARK to R.string.ar_tracking_too_dark,
            ArTrackingProblem.TOO_FEW_DETAILS to R.string.ar_tracking_too_few_details,
            ArTrackingProblem.CAMERA_BUSY to R.string.ar_tracking_camera_busy,
            ArTrackingProblem.OTHER to R.string.ar_tracking_lost,
        )
    assertEquals(ArTrackingProblem.entries.toSet(), words.keys)
    assertEquals(words.size, words.values.map { text(it) }.toSet().size)
    var state by mutableStateOf(placed)
    composeTestRule.setContent { AppTheme { ArLayoutOverlay(state, actions) } }

    words.forEach { (problem, message) ->
      state = placed.copy(trackingProblem = problem)
      composeTestRule.waitForIdle()
      node(ArLayoutTestTags.TRACKING_PROBLEM).assertIsDisplayed().assertTextEquals(text(message))
    }
  }

  /** Breaks if a tracking problem is said while the session tracks. */
  @Test
  fun noTrackingLineWhileTheSessionTracks() {
    setContent(placed)

    node(ArLayoutTestTags.TRACKING_PROBLEM).assertDoesNotExist()
  }

  // The compass.

  /**
   * Breaks if an unsure compass is not said while the anchor is still to be placed, or not with
   * what to do about it: the anchor would take a wrong heading without a word.
   */
  @Test
  fun anUnsureCompassIsSaidBeforeTheAnchor() {
    setContent(anchoring.copy(compassUnreliable = true))

    node(ArLayoutTestTags.COMPASS_UNRELIABLE)
        .assertIsDisplayed()
        .assertTextEquals(text(R.string.ar_compass_unreliable))
  }

  /**
   * Breaks if an unsure compass is still said once the anchor is placed, whose heading is kept and
   * no longer read from the compass, or if it is said while the compass is sure.
   */
  @Test
  fun theCompassIsOnlySaidWhileItMattersAndIsUnsure() {
    var state by mutableStateOf(placed.copy(compassUnreliable = true))
    composeTestRule.setContent { AppTheme { ArLayoutOverlay(state, actions) } }
    node(ArLayoutTestTags.COMPASS_UNRELIABLE).assertDoesNotExist()

    state = placed.copy(compassUnreliable = true, realigning = true)
    composeTestRule.waitForIdle()
    node(ArLayoutTestTags.COMPASS_UNRELIABLE).assertIsDisplayed()

    state = anchoring
    composeTestRule.waitForIdle()
    node(ArLayoutTestTags.COMPASS_UNRELIABLE).assertDoesNotExist()
  }

  // The selected object.

  /** Breaks if the card of the selected object does not give its name and its size. */
  @Test
  fun theSelectedObjectShowsItsNameAndSize() {
    val locale = context.resources.configuration.locales[0]
    setContent(
        placed.copy(objects = listOf(stage.copy(widthMeters = 1.8)), selectedObjectId = "stage")
    )

    node(ArLayoutTestTags.SELECTED_NAME).assertTextEquals("Main stage")
    node(ArLayoutTestTags.SELECTED_SIZE)
        .assertTextEquals(
            text(R.string.ar_layout_size, formatMeters(1.8, locale), formatMeters(4.0, locale))
        )
  }

  /** Breaks if a card is shown while nothing is selected. */
  @Test
  fun noCardWithoutASelection() {
    setContent(placed)

    node(ArLayoutTestTags.SELECTED_CARD).assertDoesNotExist()
  }

  /** Breaks if a user who may not edit the layout is offered to delete. */
  @Test
  fun aViewerHasNoDeleteButton() {
    setContent(placed.copy(selectedObjectId = "stage"))

    node(ArLayoutTestTags.DELETE).assertDoesNotExist()
  }

  /** Breaks if one tap on delete deletes at once, or if the confirmation does not delete once. */
  @Test
  fun deletingAsksForAConfirmation() {
    setContent(placed.copy(selectedObjectId = "stage", canEditLayout = true))

    node(ArLayoutTestTags.DELETE)
        .assertContentDescriptionEquals(text(R.string.ar_layout_delete))
        .performClick()
    assertEquals(0, deletes)
    composeTestRule
        .onNode(hasText(text(R.string.ar_layout_delete_title, "Main stage")))
        .assertIsDisplayed()
    node(ArLayoutTestTags.DELETE_CONFIRM).performClick()

    assertEquals(1, deletes)
    node(ArLayoutTestTags.DELETE_CONFIRM).assertDoesNotExist()
  }

  /** Breaks if cancelling the confirmation still deletes, or leaves the dialog open. */
  @Test
  fun cancellingTheConfirmationKeepsTheObject() {
    setContent(placed.copy(selectedObjectId = "stage", canEditLayout = true))

    node(ArLayoutTestTags.DELETE).performClick()
    node(ArLayoutTestTags.DELETE_DISMISS).performClick()

    assertEquals(0, deletes)
    node(ArLayoutTestTags.DELETE_CONFIRM).assertDoesNotExist()
  }

  // Adding.

  /** Breaks if a user who may not edit the layout is offered to add. */
  @Test
  fun aViewerHasNoAddButton() {
    setContent(placed)

    node(ArLayoutTestTags.ADD).assertDoesNotExist()
  }

  /** Breaks if "Add" is offered before the anchor gives the new object a place. */
  @Test
  fun noAddButtonBeforeTheAnchor() {
    setContent(anchoring.copy(canEditLayout = true))

    node(ArLayoutTestTags.ADD).assertDoesNotExist()
  }

  /** Breaks if "Add" is offered while an editor is placing the anchor again. */
  @Test
  fun noAddButtonWhileRealigning() {
    setContent(placed.copy(canEditLayout = true, realigning = true))

    node(ArLayoutTestTags.ADD).assertDoesNotExist()
  }

  /** Breaks if the kind and the trimmed name picked are not passed on once, or the dialog stays. */
  @Test
  fun pickingAKindAndANameAsksToAddIt() {
    setContent(placed.copy(canEditLayout = true))

    node(ArLayoutTestTags.ADD).assertTextEquals(text(R.string.ar_layout_add)).performClick()
    node(ArLayoutTestTags.addKind(PlacedObjectKind.TENT)).performClick()
    node(ArLayoutTestTags.ADD_NAME).performTextInput("  Tent 2 ")
    node(ArLayoutTestTags.ADD_CONFIRM).performClick()

    assertEquals(listOf(PlacedObjectKind.TENT to "Tent 2"), added)
    node(ArLayoutTestTags.ADD_CONFIRM).assertDoesNotExist()
  }

  /** Breaks if a blank name is passed on, or refused without telling the user why. */
  @Test
  fun aBlankNameIsRefusedWithAMessage() {
    setContent(placed.copy(canEditLayout = true))

    node(ArLayoutTestTags.ADD).performClick()
    node(ArLayoutTestTags.ADD_NAME).performTextInput("   ")
    node(ArLayoutTestTags.ADD_CONFIRM).performClick()

    assertEquals(emptyList<Pair<PlacedObjectKind, String>>(), added)
    // The message is merged into the field, which TalkBack reads it with.
    composeTestRule
        .onNodeWithTag(ArLayoutTestTags.ADD_NAME_ERROR, useUnmergedTree = true)
        .assertTextEquals(text(R.string.ar_layout_add_name_blank))
  }

  /** Breaks if the name can grow past what an object may have. */
  @Test
  fun theNameStopsAtTheLongestLength() {
    setContent(placed.copy(canEditLayout = true))

    node(ArLayoutTestTags.ADD).performClick()
    node(ArLayoutTestTags.ADD_NAME).performTextInput("a".repeat(PLACED_OBJECT_NAME_MAX_LENGTH + 5))
    node(ArLayoutTestTags.ADD_CONFIRM).performClick()

    assertEquals(
        listOf(PlacedObjectKind.STAGE to "a".repeat(PLACED_OBJECT_NAME_MAX_LENGTH)),
        added,
    )
  }

  /** Breaks if cancelling the dialog adds something or leaves it open. */
  @Test
  fun cancellingTheDialogAddsNothing() {
    setContent(placed.copy(canEditLayout = true))

    node(ArLayoutTestTags.ADD).performClick()
    node(ArLayoutTestTags.ADD_DISMISS).performClick()

    assertEquals(emptyList<Pair<PlacedObjectKind, String>>(), added)
    node(ArLayoutTestTags.ADD_CONFIRM).assertDoesNotExist()
  }

  /** Breaks if the user is not told where to tap while adding, "Add" stays, or cancel fails. */
  @Test
  fun addingAsksForATapOnTheGround() {
    setContent(placed.copy(canEditLayout = true, addingKind = PlacedObjectKind.TENT))

    node(ArLayoutTestTags.ADDING_HINT).assertTextEquals(text(R.string.ar_layout_adding_hint))
    node(ArLayoutTestTags.ADD).assertDoesNotExist()
    node(ArLayoutTestTags.CANCEL_ADD).performClick()

    assertEquals(1, addCancels)
  }

  // What the anchor stands at.

  /** Breaks if the origin or an object cannot be chosen, or the current choice is not marked. */
  @Test
  fun theOriginAndEachObjectCanBeChosen() {
    setContent(anchoring.copy(anchorReferenceId = "tent"))

    node(ArLayoutTestTags.ANCHOR_ORIGIN)
        .assert(hasText(text(R.string.ar_anchor_origin)))
        .assertIsNotSelected()
    node(ArLayoutTestTags.anchorObject("tent")).assertIsSelected()
    node(ArLayoutTestTags.anchorObject("stage")).performClick()
    node(ArLayoutTestTags.ANCHOR_ORIGIN).performClick()

    assertEquals(listOf("stage", null), references)
  }

  /** Breaks if the hint does not name the object chosen. */
  @Test
  fun theHintNamesTheChosenObject() {
    setContent(anchoring.copy(anchorReferenceId = "tent"))

    node(ArLayoutTestTags.ANCHOR_HINT)
        .assertTextEquals(text(R.string.ar_anchor_hint_object, "Tent 1"))
  }

  /** Breaks if a picker is shown with only the origin to choose, or the hint is lost with it. */
  @Test
  fun withoutObjectsOnlyTheHintIsShown() {
    setContent(anchoring.copy(objects = emptyList()))

    node(ArLayoutTestTags.ANCHOR_PICKER).assertDoesNotExist()
    node(ArLayoutTestTags.ANCHOR_HINT).assertTextEquals(text(R.string.ar_anchor_hint_origin))
  }

  /** Breaks if the last of many objects cannot be reached, so the user cannot stand at it. */
  @Test
  fun theLastOfManyObjectsCanBeReached() {
    val many = (1..30).map { placedObject("o$it", "Object $it", PlacedObjectKind.TABLE) }
    setContent(anchoring.copy(objects = many))

    node(ArLayoutTestTags.anchorObject("o30")).performScrollTo().performClick()

    assertEquals(listOf("o30"), references)
  }

  /** Breaks if the choice stays once the anchor is placed, when it would move nothing. */
  @Test
  fun noChoiceOnceTheAnchorIsPlaced() {
    setContent(placed)

    node(ArLayoutTestTags.ANCHOR_HINT).assertDoesNotExist()
  }

  // Realigning and turning.

  /** Breaks if "Realign" does not ask once to place the anchor again. */
  @Test
  fun realignAsksToPlaceTheAnchorAgain() {
    setContent(placed)

    node(ArLayoutTestTags.REALIGN).assertTextEquals(text(R.string.ar_layout_realign)).performClick()

    assertEquals(1, realigns)
  }

  /** Breaks if "Realign" or a turn button is offered before there is an anchor. */
  @Test
  fun noRealignNorTurnBeforeTheAnchor() {
    setContent(anchoring)

    node(ArLayoutTestTags.REALIGN).assertDoesNotExist()
    node(ArLayoutTestTags.TURN_LEFT).assertDoesNotExist()
    node(ArLayoutTestTags.TURN_RIGHT).assertDoesNotExist()
  }

  /** Breaks if realigning does not offer the choice again with a cancel that ends it once. */
  @Test
  fun realigningOffersTheChoiceAndACancel() {
    setContent(placed.copy(realigning = true))

    node(ArLayoutTestTags.REALIGN).assertDoesNotExist()
    node(ArLayoutTestTags.ANCHOR_PICKER).assertIsDisplayed()
    node(ArLayoutTestTags.CANCEL_REALIGN).performClick()

    assertEquals(1, realignCancels)
  }

  /** Breaks if a turn button is not named, or turns by another step or way than its own. */
  @Test
  fun theTurnButtonsNudgeByTheStep() {
    setContent(placed)

    node(ArLayoutTestTags.TURN_LEFT)
        .assertContentDescriptionEquals(text(R.string.ar_layout_turn_left))
        .performClick()
    node(ArLayoutTestTags.TURN_RIGHT)
        .assertContentDescriptionEquals(text(R.string.ar_layout_turn_right))
        .performClick()

    assertEquals(listOf(LAYOUT_NUDGE_DEGREES, -LAYOUT_NUDGE_DEGREES), nudges)
  }

  /** Breaks if an anchor placed with no heading does not ask to turn the layout by hand. */
  @Test
  fun anUnknownHeadingIsSaid() {
    setContent(placed.copy(anchorHeadingDegrees = null))

    node(ArLayoutTestTags.HEADING_UNKNOWN)
        .assertTextEquals(text(R.string.ar_layout_heading_unknown))
  }

  /** Breaks if the heading line shows while the heading is known. */
  @Test
  fun noHeadingLineWhenKnown() {
    setContent(placed)
    node(ArLayoutTestTags.HEADING_UNKNOWN).assertDoesNotExist()
  }

  /** Breaks if the heading line shows before an anchor gives the layout a direction to turn. */
  @Test
  fun noHeadingLineBeforeTheAnchor() {
    setContent(anchoring)
    node(ArLayoutTestTags.HEADING_UNKNOWN).assertDoesNotExist()
  }

  // Loading, empty and errors.

  /** Breaks if the loading mark is missing, not read out, or stays once the objects are read. */
  @Test
  fun loadingShowsAMarkUntilTheObjectsAreRead() {
    setContent(ArUiState())

    composeTestRule
        .onNodeWithContentDescription(text(R.string.ar_layout_loading))
        .assertIsDisplayed()
    node(ArLayoutTestTags.EMPTY).assertDoesNotExist()
  }

  /** Breaks if an empty site is not said, or a viewer is told they may add. */
  @Test
  fun anEmptySiteIsSaid() {
    setContent(anchoring.copy(objects = emptyList()))

    node(ArLayoutTestTags.LOADING).assertDoesNotExist()
    node(ArLayoutTestTags.EMPTY).assertTextEquals(text(R.string.ar_layout_empty))
    node(ArLayoutTestTags.EMPTY_EDITOR).assertDoesNotExist()
  }

  /** Breaks if the empty hint does not follow anchor placement and realignment. */
  @Test
  fun theEmptyEditorHintFollowsAnchorPlacement() {
    val state = mutableStateOf(anchoring.copy(objects = emptyList(), canEditLayout = true))
    composeTestRule.setContent { AppTheme { ArLayoutOverlay(state.value, actions) } }

    node(ArLayoutTestTags.EMPTY_EDITOR).assertTextEquals(text(R.string.ar_layout_empty_editor))

    composeTestRule.runOnIdle { state.value = state.value.copy(phase = ArPhase.ANCHOR_PLACED) }
    node(ArLayoutTestTags.EMPTY_EDITOR)
        .assertTextEquals(text(R.string.ar_layout_empty_editor_ready))

    composeTestRule.runOnIdle { state.value = state.value.copy(realigning = true) }
    node(ArLayoutTestTags.EMPTY_EDITOR).assertTextEquals(text(R.string.ar_layout_empty_editor))
  }

  /** Breaks if objects that could not be read are not reported, or reported as an empty site. */
  @Test
  fun objectsThatCouldNotBeReadAreReported() {
    setContent(placed.copy(objects = emptyList(), objectsUnavailable = true))

    node(ArLayoutTestTags.OBJECTS_UNAVAILABLE)
        .assertTextEquals(text(R.string.ar_layout_objects_unavailable))
    node(ArLayoutTestTags.EMPTY).assertDoesNotExist()
  }

  /** Breaks if an add or delete that stored nothing is not reported. */
  @Test
  fun aFailedWriteIsReported() {
    setContent(placed.copy(writeFailed = true))

    node(ArLayoutTestTags.WRITE_FAILED).assertTextEquals(text(R.string.ar_layout_write_failed))
    node(ArLayoutTestTags.OBJECTS_UNAVAILABLE).assertDoesNotExist()
  }

  /** Breaks if an added object is not said, or the screen is told so before it was shown. */
  @Test
  fun anAddIsSaidThenMarkedShown() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(placed.copy(lastChange = ArChange.ADDED))

    node(ArLayoutTestTags.CHANGE).assertTextEquals(text(R.string.ar_layout_added))
    assertEquals(0, changesShown)
    composeTestRule.mainClock.advanceTimeBy(CHANGE_SHOWN_MILLIS + 100)
    composeTestRule.waitForIdle()

    assertEquals(1, changesShown)
  }

  /** Breaks if a deleted object is said as another change. */
  @Test
  fun aDeleteIsSaid() {
    setContent(placed.copy(lastChange = ArChange.DELETED))

    node(ArLayoutTestTags.CHANGE).assertTextEquals(text(R.string.ar_layout_deleted))
  }

  /** Breaks if the screen is told a change was shown while there was none. */
  @Test
  fun noChangeIsMarkedShownWithoutOne() {
    composeTestRule.mainClock.autoAdvance = false
    setContent(placed)
    composeTestRule.mainClock.advanceTimeBy(CHANGE_SHOWN_MILLIS + 100)
    composeTestRule.waitForIdle()

    node(ArLayoutTestTags.CHANGE).assertDoesNotExist()
    assertEquals(0, changesShown)
  }

  // The previews.

  /** Breaks if the preview before the anchor no longer builds. */
  @Test
  fun theAnchoringPreviewRenders() {
    composeTestRule.setContent { ArLayoutAnchoringPreview() }
    node(ArLayoutTestTags.ANCHOR_PICKER).assertIsDisplayed()
  }

  /** Breaks if the preview of the layout in place no longer builds. */
  @Test
  fun theInPlacePreviewRenders() {
    composeTestRule.setContent { ArLayoutInPlacePreview() }
    node(ArLayoutTestTags.SELECTED_CARD).assertIsDisplayed()
  }

  /** Breaks if the preview of an object being added no longer builds. */
  @Test
  fun theAddingPreviewRenders() {
    composeTestRule.setContent { ArLayoutAddingPreview() }
    node(ArLayoutTestTags.ADDING_HINT).assertIsDisplayed()
  }

  /** Breaks if the preview of an unknown heading no longer builds. */
  @Test
  fun theHeadingUnknownPreviewRenders() {
    composeTestRule.setContent { ArLayoutHeadingUnknownPreview() }
    node(ArLayoutTestTags.HEADING_UNKNOWN).assertIsDisplayed()
  }

  /** Breaks if the preview of the loading no longer builds. */
  @Test
  fun theLoadingPreviewRenders() {
    composeTestRule.setContent { ArLayoutLoadingPreview() }
    node(ArLayoutTestTags.LOADING).assertIsDisplayed()
  }
}
