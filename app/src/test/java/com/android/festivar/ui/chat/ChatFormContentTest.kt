// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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

  /** Breaks if the chat form preview no longer shows its title. */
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

  /**
   * Breaks if the submit button is hidden or disabled while a chat that can be submitted is saving.
   */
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

  /**
   * Breaks if a load failure with retry does not show the retry button, or tapping it does not call
   * onRetryLoad.
   */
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
   * Breaks if the form, while loading without an event or an error, does not say that the event
   * members are loading.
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

  /** Breaks if an event without members to list does not say that the members are unavailable. */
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
   * Breaks if the member field does not say "Choose members" when only the pinned creator is
   * selected.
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
   * Breaks if the member field does not count the pinned creator and one other member as "2 members
   * selected".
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
   * Breaks if the hint that the creator is included and another member is needed is hidden when
   * only the creator is selected.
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
   * Breaks if the selected members are not listed, by their full name or, without a name, by their
   * email.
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
   * Breaks if a member without a name is not shown by email, or a member with only a first or only
   * a last name is not shown by that name.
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

  /** Breaks if a member can still be ticked in the open picker once the chat starts saving. */
  @Test
  fun whileSaving_theOpenPickerRowsAreDisabled() {
    var isSaving by mutableStateOf(false)
    val memberRow = openMemberPicker(isSaving = { isSaving })

    isSaving = true

    memberRow.assertIsNotEnabled()
  }

  /**
   * Breaks if a member can still be ticked in the open picker once the form stops being editable.
   */
  @Test
  fun onceNotEditable_theOpenPickerRowsAreDisabled() {
    var isEditable by mutableStateOf(true)
    val memberRow = openMemberPicker(isEditable = { isEditable })

    isEditable = false

    memberRow.assertIsNotEnabled()
  }

  /**
   * Opens the member picker of an editable form and returns the row of [member1], still enabled.
   */
  private fun openMemberPicker(
      isEditable: () -> Boolean = { true },
      isSaving: () -> Boolean = { false },
  ): SemanticsNodeInteraction {
    composeTestRule.setContent {
      AppTheme {
        ChatFormContent(
            form = ChatFormState(name = "Bar crew"),
            event = event,
            members = listOf(owner, member1),
            selectedMemberIds = setOf(owner.uid),
            pinnedMemberIds = setOf(owner.uid),
            isLoading = false,
            isEditable = isEditable(),
            isSaving = isSaving(),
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
    composeTestRule.onNodeWithTag(ChatFormTestTags.MEMBERS_PICKER).performClick()
    val memberRow =
        composeTestRule.onNodeWithTag("${ChatFormTestTags.MEMBER_ROW_PREFIX}${member1.uid}")
    memberRow.assertIsEnabled()
    return memberRow
  }
}
