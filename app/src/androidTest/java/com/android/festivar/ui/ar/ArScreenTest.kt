// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.model.ar.HeadingSource
import com.android.festivar.model.authentication.FakeAuthRepository
import com.android.festivar.model.datarepository.DataRepositoryLocal
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.EventsRepositoryLocal
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepositoryLocal
import com.android.festivar.model.user.User
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val EVENT = "event-1"
private const val USER = "user-1"

/** The AR screen with its view model, over a stand-in for the camera. */
@RunWith(AndroidJUnit4::class)
class ArScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Breaks if the kind and the name picked in the dialog of the screen do not start an add in the
   * view model or the next ground tap stores the wrong name.
   */
  @Test
  fun theKindAndTheNamePickedOnTheScreenStartAnAdd() {
    val start = ZonedDateTime.now()
    val event =
        Event(
            eventId = EVENT,
            ownerId = USER,
            title = "Summer festival",
            members = listOf(User(USER)),
            roles = mapOf(USER to Role.OWNER),
            startDate = start,
            endDate = start.plusHours(2),
        )
    val viewModel =
        ArViewModel(
            EVENT,
            USER,
            DataRepositoryLocal(
                authRepository = FakeAuthRepository(currentUser = null),
                eventsRepository = EventsRepositoryLocal(listOf(event)),
                placedObjectsRepository = PlacedObjectsRepositoryLocal(),
            ),
            object : HeadingSource {
              override val headings = emptyFlow<Double>()
            },
        )
    composeTestRule.setContent {
      AppTheme {
        ArScreen(
            title = "Summer festival",
            onBack = {},
            onCheckAgain = {},
            viewModel = viewModel,
            camera = { Box(Modifier.fillMaxSize()) },
        )
      }
    }
    composeTestRule.waitUntil { viewModel.uiState.value.canEditLayout }
    composeTestRule.runOnUiThread {
      viewModel.onPlaneFound()
      viewModel.onAnchorPlaced(null)
    }

    composeTestRule.onNodeWithTag(ArLayoutTestTags.ADD).performClick()
    composeTestRule.onNodeWithTag(ArLayoutTestTags.addKind(PlacedObjectKind.TENT)).performClick()
    composeTestRule.onNodeWithTag(ArLayoutTestTags.ADD_NAME).performTextInput("Tent 2")
    composeTestRule.onNodeWithTag(ArLayoutTestTags.ADD_CONFIRM).performClick()
    composeTestRule.waitForIdle()

    assertEquals(PlacedObjectKind.TENT, viewModel.uiState.value.addingKind)
    assertEquals(GroundTap.ADD_OBJECT, viewModel.uiState.value.groundTap)

    composeTestRule.runOnUiThread { viewModel.onGroundTapped(0.0, 0.0) }
    composeTestRule.waitUntil { viewModel.uiState.value.objects.isNotEmpty() }
    assertEquals("Tent 2", viewModel.uiState.value.objects.single().name)
  }
}
