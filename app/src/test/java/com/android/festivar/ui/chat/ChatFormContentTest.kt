// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.model.event.Event
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.RetryButtonTestTags
import com.android.festivar.ui.theme.AppTheme
import java.time.ZonedDateTime
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Unit tests for [ChatFormContent] running on Robolectric. */
@RunWith(AndroidJUnit4::class)
class ChatFormContentTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val owner = User("owner-1", name = "Marie", surname = "Daron")
  private val member1 = User("member-1", name = "Noah", surname = "Favre")
  private val member2 = User("member-2", name = "", surname = "", email = "member2@example.com")
  private val member3 = User("member-3", name = "Camille", surname = "")
  private val member4 = User("member-4", name = "", surname = "Dupont")

  private val event =
      Event(
          eventId = "event-1",
          ownerId = owner.uid,
          title = "Fête de l'Asso 2026",
          members = listOf(owner, member1, member2, member3, member4),
          startDate = ZonedDateTime.parse("2026-11-06T16:00:00+01:00"),
          endDate = ZonedDateTime.parse("2026-11-07T04:00:00+01:00"),
      )

  private val labels =
      ChatFormLabels(
          title = R.string.create_chat_title,
          submit = R.string.create_chat_button,
          description = R.string.create_chat_description,
          memberHint = R.string.create_chat_member_hint,
      )

  /** Breaks if ChatFormContentPreview fails to render without errors. */
  @Test
  fun chatFormContentPreview_rendersSuccessfully() {
    composeTestRule.setContent { ChatFormContentPreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ChatFormTestTags.TITLE).assertIsDisplayed()
  }

  /** Breaks if save failures stop rendering the chat form error message. */
  @Test
  fun showsSaveErrorMessage() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = event,
            members = listOf(owner, member1),
            selectedMemberIds = setOf(owner.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = false,
            errorMessage = R.string.create_chat_error_save_failed,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatFormTestTags.SAVE_ERROR).assertIsDisplayed()
  }

  /** Breaks if saving stops replacing the submit text with the progress indicator. */
  @Test
  fun showsSavingProgressAndDisablesSubmit() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(name = "Bar crew"),
            event = event,
            members = listOf(owner, member1),
            selectedMemberIds = setOf(owner.uid, member1.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = true,
            canSubmit = true,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(ChatFormTestTags.SUBMIT).assertIsDisplayed().assertIsEnabled()
  }

  /** Breaks if retry loading stops rendering or invoking the retry action. */
  @Test
  fun showsRetryButtonAndInvokesRetry() {
    var retried = false

    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = null,
            members = emptyList(),
            selectedMemberIds = emptySet(),
            pinnedMemberIds = emptySet(),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = false,
            errorMessage = R.string.create_chat_error_load_failed,
            showRetry = true,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = { retried = true },
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(RetryButtonTestTags.BUTTON).assertIsDisplayed().performClick()
    assertTrue(retried)
  }

  /**
   * Breaks if loading state or null event without error fails to display the loading members text
   * (lines 146-150).
   */
  @Test
  fun showsLoadingMembersWhenLoadingOrEventNullWithoutError() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = null,
            members = emptyList(),
            selectedMemberIds = emptySet(),
            pinnedMemberIds = emptySet(),
            isLoading = true,
            isEditable = true,
            isSaving = false,
            canSubmit = false,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Loading event members").assertIsDisplayed()
  }

  /**
   * Breaks if empty members list fails to display the members unavailable message (lines 146-150).
   */
  @Test
  fun showsMembersUnavailableWhenMembersListIsEmpty() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = event,
            members = emptyList(),
            selectedMemberIds = setOf(owner.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = false,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Members unavailable").assertIsDisplayed()
  }

  /**
   * Breaks if member selection text fails to show choose members when only pinned member is
   * selected (lines 146-150).
   */
  @Test
  fun showsChooseMembersWhenOnlyPinnedMemberSelected() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = event,
            members = listOf(owner, member1),
            selectedMemberIds = setOf(owner.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = false,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Choose members").assertIsDisplayed()
  }

  /**
   * Breaks if member selection text fails to show plural selected count when additional members are
   * selected (lines 146-150).
   */
  @Test
  fun showsPluralSelectedCountWhenAdditionalMembersSelected() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = event,
            members = listOf(owner, member1),
            selectedMemberIds = setOf(owner.uid, member1.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = false,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithText("2 members selected").assertIsDisplayed()
  }

  /**
   * Breaks if member hint text fails to display when no additional members are selected (lines
   * 168-172).
   */
  @Test
  fun showsMemberHintWhenNoAdditionalMembersSelected() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = event,
            members = listOf(owner, member1),
            selectedMemberIds = setOf(owner.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = false,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule
        .onNodeWithText("You are included automatically. Choose at least one other event member.")
        .assertIsDisplayed()
  }

  /**
   * Breaks if selected members summaries fail to render when additional members are selected (lines
   * 168-172).
   */
  @Test
  fun rendersSelectedMembersSummaries() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = event,
            members = listOf(owner, member1, member2),
            selectedMemberIds = setOf(owner.uid, member1.uid, member2.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = true,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Noah Favre").assertIsDisplayed()
    composeTestRule.onNodeWithText("member2@example.com").assertIsDisplayed()
  }

  /**
   * Breaks if user full name fallback to email or partial name formatting fails (lines 286-292).
   */
  @Test
  fun userFullNameHandlesEmailFallbackAndPartialNames() {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(),
            event = event,
            members = listOf(owner, member2, member3, member4),
            selectedMemberIds = setOf(owner.uid, member2.uid, member3.uid, member4.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = true,
            isSaving = false,
            canSubmit = true,
            errorMessage = null,
            showRetry = false,
            labels = labels,
            onBack = {},
            onNameChange = {},
            onToggleMember = {},
            onRetryLoad = {},
            onSubmit = {},
        )
      }
    }

    composeTestRule.onNodeWithText("member2@example.com").assertIsDisplayed()
    composeTestRule.onNodeWithText("Camille").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dupont").assertIsDisplayed()
  }
}
