package com.android.festivar.ui.event.details

// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.joinCodeOf
import com.android.festivar.model.event.role.Role
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.task.Task
import com.android.festivar.model.user.User
import com.android.festivar.ui.components.PillStyle
import com.android.festivar.ui.components.StatusPill
import com.android.festivar.ui.components.datetime.formatEventDateTimeAndLocation
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.layout.DeleteMenuItem
import com.android.festivar.ui.components.layout.EditDeleteMenu
import com.android.festivar.ui.components.layout.Hairline
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.states.EmptyStateCard
import com.android.festivar.ui.components.states.NoticeSnackbar
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.components.states.page
import com.android.festivar.ui.event.map.eventTaskPins
import com.android.festivar.ui.theme.AppTheme
import com.android.festivar.ui.theme.NumeralLarge
import java.time.ZoneId
import java.time.ZonedDateTime

/** The space around the page. */
private val PagePadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)

/** The horizontal space between the edges of the screen and its snackbar and button. */
private val PageHorizontalPadding = 20.dp

/** The space between the sections of the details. */
private val ContentSpacing = 12.dp

/** The space between the lines of the header: title, subtitle and description. */
private val HeaderSpacing = 4.dp

/** The space between the title of the event and its status pill. */
private val TitleRowSpacing = 8.dp

/** The extra space above the description of the event. */
private val DescriptionTopPadding = 8.dp

/** The corner radius of the open tasks card and of the links card. */
private val CardCornerRadius = 12.dp

/** The space inside the open tasks card. */
private val OpenTasksStatPadding = 14.dp

/** The space between the number of open tasks and the total count. */
private val TaskCountStartPadding = 4.dp

/** The space above the total count, to align it with the large numeral. */
private val TaskCountTopPadding = 12.dp

/** The indent of the lines between the link rows, past their icon. */
private val HairlineStartPadding = 68.dp

/** The horizontal space inside a link row. */
private val LinkRowHorizontalPadding = 16.dp

/** The vertical space inside a link row. */
private val LinkRowVerticalPadding = 12.dp

/** The opacity Material gives to disabled content. */
private const val DISABLED_CONTENT_ALPHA = 0.38f

/** The space between the icon, the label and the chevron of a link row. */
private val LinkRowSpacing = 12.dp

/** The size of the circle behind the icon of a link row. */
private val LinkIconCircleSize = 40.dp

/** The size of the icons of the link rows and of the 'See tasks' button. */
private val IconSize = 24.dp

/** The vertical space around the join code row. */
private val JoinCodeRowVerticalPadding = 2.dp

/** The space between the label, the code and the share button of the join code row. */
private val JoinCodeRowSpacing = 16.dp

/** The space above the 'See tasks' button. */
private val SeeTasksButtonTopPadding = 12.dp

/** The space under the 'See tasks' button. */
private val SeeTasksButtonBottomPadding = 24.dp

/** The height of the 'See tasks' button. */
private val SeeTasksButtonHeight = 44.dp

/** The corner radius of the 'See tasks' button. */
private val SeeTasksButtonCornerRadius = 10.dp

/** The space between the icon and the label of the 'See tasks' button. */
private val SeeTasksLabelStartPadding = 8.dp

/** Test tags named after the tags of the "Event details" frames in Figma. */
object EventDetailsScreenTestTags {
  const val BACK_BUTTON = "backButton"
  const val EVENT_NAME = "eventName"
  const val OPEN_TASKS_STAT = "openTasksStat"
  const val JOIN_CODE_ROW = "joinCodeRow"
  const val JOIN_CODE_VALUE = "joinCodeValue"
  const val JOIN_CODE_SHARE_BUTTON = "joinCodeShareButton"
  const val STATUS_CHIP = "statusChip"
  const val SUBTITLE = "eventSubtitle"
  const val DESCRIPTION = "eventDescription"
  const val SEE_TASKS_BUTTON = "seeTasksButton"
  const val ANNOUNCEMENTS_ROW = "announcementsRow"
  const val CHATS_ROW = "chatsRow"
  const val AR_ROW = "arRow"
  const val MEMBERS_CARD = "membersCard"
  const val MEMBERS_SHEET = "membersSheet"
  const val MORE_ACTIONS_BUTTON = "eventMoreActionsButton"
  const val EDIT_MENU_ITEM = "eventEditMenuItem"
  const val DELETE_MENU_ITEM = "eventDeleteMenuItem"
  const val DELETE_DIALOG = "eventDeleteDialog"
  const val DELETE_CONFIRM_BUTTON = "eventDeleteConfirmButton"
  const val DELETE_DISMISS_BUTTON = "eventDeleteDismissButton"
  const val ACTION_ERROR = "eventDetailsActionError"
  const val CHANGE_ROLE_CONFIRM = "changeRoleConfirmButton"
  const val KICK_CONFIRM = "kickConfirmButton"
  const val ROLES_LINK = "rolesLink"
  const val LEAVE_MENU_ITEM = "eventLeaveMenuItem"
  const val LEAVE_DIALOG = "eventLeaveDialog"
  const val LEAVE_CONFIRM_BUTTON = "eventLeaveConfirmButton"
  const val LEAVE_DISMISS_BUTTON = "eventLeaveDismissButton"
}

/** Callbacks handled by the Event Details screen. */
class EventDetailsActions(
    val onBack: () -> Unit = {},
    val onTasksButtonClicked: () -> Unit = {},
    val onAnnouncementsClicked: () -> Unit = {},
    val onChatsClicked: () -> Unit = {},
    val onMapClicked: () -> Unit = {},
    val onSetPositionClicked: () -> Unit = {},
    val onArClicked: () -> Unit = {},
    val onEditClicked: () -> Unit = {},
    val onDeleteEvent: () -> Unit = {},
    val onChangeRole: (userId: String, newRole: Role) -> Unit = { _, _ -> },
    val onKick: (userId: String) -> Unit = {},
    val onErrorShown: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onLeaveEvent: () -> Unit = {},
)

/**
 * Displays the details of an event loaded by [viewModel]. Swiping down reloads it.
 *
 * The screen is stateless with respect to data loading: it observes the ViewModel's state and
 * forwards user actions through [EventDetailsActions].
 *
 * @param viewModel the ViewModel providing the event and loading error state.
 * @param onBack called when the back button is clicked.
 * @param onTasksButtonClicked called when the "See tasks" button is clicked.
 * @param onAnnouncementsClicked called when the "Announcements" row is clicked.
 * @param onChatsClicked called when the "Chats" row is clicked.
 * @param onMapClicked called when the map card is clicked, to open the full-screen map.
 * @param onSetPositionClicked called when a member who can edit an event without a location asks to
 *   place it on the map.
 * @param onEditClicked called when the organizer picks "Edit event" in the menu.
 * @param modifier modifier applied to the event content.
 * @param onEventDeleted called once the event is deleted, from this screen or elsewhere, to leave
 *   the screen.
 * @param onKicked called once a reload finds that the current user is no longer a member of the
 *   event (e.g. they were kicked), to leave the screen.
 * @param onArClicked called with the title of the event when the "AR view" row is clicked.
 * @param onEventGone called once a load finds that the event cannot be found (e.g. it was deleted),
 *   to leave the screen.
 * @param onEventLeft called once the current user has left the event, to leave the screen.
 */
@Composable
fun EventDetailsScreen(
    viewModel: EventDetailsViewModel,
    onBack: () -> Unit,
    onTasksButtonClicked: () -> Unit,
    onAnnouncementsClicked: () -> Unit,
    onChatsClicked: () -> Unit,
    onEditClicked: () -> Unit,
    modifier: Modifier = Modifier,
    onMapClicked: () -> Unit = {},
    onSetPositionClicked: () -> Unit = {},
    onEventDeleted: () -> Unit = {},
    onKicked: () -> Unit = {},
    onArClicked: (title: String) -> Unit = {},
    onEventGone: () -> Unit = {},
    onEventLeft: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsState()
  // Reloads each time the screen comes back, so a change made elsewhere (e.g. a kick) shows up.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.fetchEvent() }
  // The latest callback is called, even if the caller passed a new one during the deletion.
  // Each flag is read once here, as the key and in the body: an effect starts after the
  // composition, so reading the state inside it could call a callback twice.
  val currentOnEventDeleted by rememberUpdatedState(onEventDeleted)
  val isDeleted = uiState.isDeleted
  LaunchedEffect(isDeleted) { if (isDeleted) currentOnEventDeleted() }
  val currentOnKicked by rememberUpdatedState(onKicked)
  val isKicked = uiState.isKicked
  LaunchedEffect(isKicked) { if (isKicked) currentOnKicked() }
  val currentOnEventGone by rememberUpdatedState(onEventGone)
  val isGone = uiState.isGone
  LaunchedEffect(isGone) { if (isGone) currentOnEventGone() }
  val currentOnEventLeft by rememberUpdatedState(onEventLeft)
  val hasLeft = uiState.hasLeft
  LaunchedEffect(hasLeft) { if (hasLeft) currentOnEventLeft() }

  EventDetailsContent(
      state = uiState,
      actions =
          EventDetailsActions(
              onBack = onBack,
              onTasksButtonClicked = onTasksButtonClicked,
              onAnnouncementsClicked = onAnnouncementsClicked,
              onChatsClicked = onChatsClicked,
              onMapClicked = onMapClicked,
              onSetPositionClicked = onSetPositionClicked,
              onArClicked = { uiState.event?.let { onArClicked(it.title) } },
              onEditClicked = onEditClicked,
              onDeleteEvent = viewModel::deleteEvent,
              onChangeRole = viewModel::changeRole,
              onKick = viewModel::kickMember,
              onErrorShown = viewModel::clearError,
              onRefresh = viewModel::fetchEvent,
              onLeaveEvent = viewModel::leaveEvent,
          ),
      modifier = modifier,
  )
}

/**
 * The stateless details screen: everything it shows comes from [state]. Deleting the event first
 * asks for a confirmation; [EventDetailsActions.onDeleteEvent] is called only once the organizer
 * confirms. Leaving the event does the same with [EventDetailsActions.onLeaveEvent].
 */
@Composable
private fun EventDetailsContent(
    state: EventDetailsUIState,
    actions: EventDetailsActions,
    modifier: Modifier = Modifier,
) {
  val event = state.event
  var showDeleteConfirmation by rememberSaveable { mutableStateOf(false) }
  var showLeaveConfirmation by rememberSaveable { mutableStateOf(false) }
  val showEdit = state.permissions.canEditEvent
  Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        EventDetailsTopBar(
            onBack = actions.onBack,
            showMenu = !state.isDeleting && (showEdit || state.canDelete || state.canLeave),
            showEdit = showEdit,
            onEditClicked = actions.onEditClicked,
            onDeleteClicked = { showDeleteConfirmation = true }.takeIf { state.canDelete },
            onLeaveClicked = { showLeaveConfirmation = true }.takeIf { state.canLeave },
        )
      },
      bottomBar = {
        if (event != null && state.permissions.canSeeTasks) {
          EventDetailsBottomBar(onTasksButtonClicked = actions.onTasksButtonClicked)
        }
      },
      snackbarHost = {
        if (event != null && state.errorMsg != null) {
          NoticeSnackbar(
              message = stringResource(state.errorMsg),
              actionLabel = stringResource(R.string.action_dismiss),
              onAction = actions.onErrorShown,
              modifier =
                  Modifier.padding(horizontal = PageHorizontalPadding)
                      .testTag(EventDetailsScreenTestTags.ACTION_ERROR),
          )
        }
      },
  ) { paddingValues ->
    RefreshableStateList(
        isLoading = state.isLoading,
        hasNoItems = event == null,
        errorMessage =
            if (state.hasLoadError) stringResource(R.string.event_details_fetch_error) else null,
        onRefresh = actions.onRefresh,
        modifier = modifier.fillMaxSize().padding(paddingValues),
        contentPadding = PagePadding,
    ) {
      page(event) { EventInfo(event = it, state = state, actions = actions) }
    }
  }
  if (showDeleteConfirmation && event != null) {
    FestivarConfirmDialog(
        title = stringResource(R.string.event_details_delete_confirmation_title, event.title),
        message = stringResource(R.string.event_details_delete_confirmation_message),
        confirmText = stringResource(R.string.event_details_delete_confirm),
        dismissText = stringResource(R.string.event_details_keep_event),
        onConfirm = {
          showDeleteConfirmation = false
          actions.onDeleteEvent()
        },
        onDismiss = { showDeleteConfirmation = false },
        modifier = Modifier.testTag(EventDetailsScreenTestTags.DELETE_DIALOG),
        confirmModifier = Modifier.testTag(EventDetailsScreenTestTags.DELETE_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(EventDetailsScreenTestTags.DELETE_DISMISS_BUTTON),
    )
  }
  if (showLeaveConfirmation && event != null) {
    FestivarConfirmDialog(
        title = stringResource(R.string.event_details_leave_confirm_title, event.title),
        message = stringResource(R.string.event_details_leave_confirm_message),
        confirmText = stringResource(R.string.event_details_leave_confirm),
        dismissText = stringResource(R.string.event_details_leave_stay),
        onConfirm = {
          showLeaveConfirmation = false
          actions.onLeaveEvent()
        },
        onDismiss = { showLeaveConfirmation = false },
        modifier = Modifier.testTag(EventDetailsScreenTestTags.LEAVE_DIALOG),
        confirmModifier = Modifier.testTag(EventDetailsScreenTestTags.LEAVE_CONFIRM_BUTTON),
        dismissModifier = Modifier.testTag(EventDetailsScreenTestTags.LEAVE_DISMISS_BUTTON),
    )
  }
}

/**
 * Displays the loaded event, including its task summary, a row opening its announcements and its
 * identifying information. The task summary and the members are shown only if the
 * [EventDetailsUIState.permissions] of the current user allow it.
 */
@Composable
private fun EventInfo(
    event: Event,
    state: EventDetailsUIState,
    actions: EventDetailsActions,
) {
  Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(ContentSpacing),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HeaderSpacing),
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(TitleRowSpacing),
      ) {
        Text(
            text = event.title,
            modifier = Modifier.weight(1f).testTag(EventDetailsScreenTestTags.EVENT_NAME),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.headlineMedium,
        )
        StatusPill(
            label =
                stringResource(
                    if (event.closed) R.string.event_details_status_closed
                    else R.string.event_details_status_open
                ),
            style = if (event.closed) PillStyle.OUTLINED else PillStyle.LIME,
            modifier = Modifier.testTag(EventDetailsScreenTestTags.STATUS_CHIP),
        )
      }
      Text(
          text = formatEventDateTimeAndLocation(event),
          modifier = Modifier.testTag(EventDetailsScreenTestTags.SUBTITLE),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium,
      )
      if (event.description.isNotBlank()) {
        Text(
            text = event.description,
            modifier =
                Modifier.padding(top = DescriptionTopPadding)
                    .testTag(EventDetailsScreenTestTags.DESCRIPTION),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
    }

    if (state.permissions.canSeeTasks) {
      OpenTasksStat(event)
    }

    JoinCodeRow(code = joinCodeOf(event))

    EventLinks(event = event, state = state, actions = actions)

    val location = event.location
    if (location != null) {
      EventLocationCard(
          location = location.position,
          taskPins = eventTaskPins(event.tasks, state.permissions.canSeeTasks),
          onClick = actions.onMapClicked,
      )
    } else if (state.permissions.canEditEvent) {
      EmptyStateCard(
          title = stringResource(R.string.event_details_position_title),
          subtitle = stringResource(R.string.event_details_position_subtitle),
          actionLabel = stringResource(R.string.event_details_position_action),
          onAction = actions.onSetPositionClicked,
          modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

/** The number of open tasks of the [event] out of all its tasks. */
@Composable
private fun OpenTasksStat(event: Event) {
  val openTasks = event.tasks.count { !it.completed }
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(CardCornerRadius))
              .background(MaterialTheme.colorScheme.surfaceContainerLow)
              .padding(OpenTasksStatPadding)
              .testTag(EventDetailsScreenTestTags.OPEN_TASKS_STAT),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = openTasks.toString(),
            color = MaterialTheme.colorScheme.onSurface,
            style = NumeralLarge,
        )
        Text(
            text = stringResource(R.string.event_details_tasks_count, event.tasks.size),
            modifier = Modifier.padding(start = TaskCountStartPadding, top = TaskCountTopPadding),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
      }
      Text(
          text = stringResource(R.string.event_details_tasks_still_open),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/**
 * The card under the join code, as in Figma: the "Announcements" row, the "Chats" row if the
 * current user can see the chats, the "AR view" row if they can see the AR view, then the
 * [MembersEntry] row if they can see the members. The "AR view" row is greyed out while the app is
 * offline, as the AR screens need a connection.
 */
@Composable
private fun EventLinks(event: Event, state: EventDetailsUIState, actions: EventDetailsActions) {
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(CardCornerRadius))
              .background(MaterialTheme.colorScheme.surfaceContainerLow)
  ) {
    EventLinkRow(
        icon = painterResource(R.drawable.ic_notifications),
        textRes = R.string.event_details_announcements,
        tag = EventDetailsScreenTestTags.ANNOUNCEMENTS_ROW,
        onClick = actions.onAnnouncementsClicked,
    )
    if (state.permissions.canSeeChats) {
      Hairline(modifier = Modifier.padding(start = HairlineStartPadding))
      EventLinkRow(
          icon = painterResource(R.drawable.ic_forum),
          textRes = R.string.event_details_chats,
          tag = EventDetailsScreenTestTags.CHATS_ROW,
          onClick = actions.onChatsClicked,
      )
    }
    if (state.permissions.canSeeAr) {
      Hairline(modifier = Modifier.padding(start = HairlineStartPadding))
      EventLinkRow(
          // The design has no icon for AR yet: this one comes from the Material icons.
          icon = rememberVectorPainter(Icons.Outlined.ViewInAr),
          textRes = R.string.event_details_ar,
          tag = EventDetailsScreenTestTags.AR_ROW,
          onClick = actions.onArClicked,
          // The AR view needs a connection; a row has no room for the message.
          enabled = LocalIsOnline.current,
      )
    }
    if (state.permissions.canSeeMembers) {
      Hairline(modifier = Modifier.padding(start = HairlineStartPadding))
      MembersEntry(event = event, state = state, actions = actions)
    }
  }
}

/**
 * Row of the [EventLinks] card opening another screen of the event: an icon in a circle, a label
 * and a chevron.
 *
 * @param icon the icon shown in the circle.
 * @param textRes the label of the row.
 * @param tag the test tag of the row.
 * @param onClick called when the row is clicked.
 * @param enabled false greys the row out and ignores taps.
 */
@Composable
private fun EventLinkRow(
    icon: Painter,
    @StringRes textRes: Int,
    tag: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clickable(enabled = enabled, onClick = onClick)
              .padding(horizontal = LinkRowHorizontalPadding, vertical = LinkRowVerticalPadding)
              // 0.38 is the opacity Material gives to disabled content.
              .alpha(if (enabled) 1f else DISABLED_CONTENT_ALPHA)
              .testTag(tag),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(LinkRowSpacing),
  ) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(LinkIconCircleSize)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
    ) {
      Icon(
          painter = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(IconSize),
      )
    }
    Text(
        text = stringResource(textRes),
        modifier = Modifier.weight(1f),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleSmall,
    )
    Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * The event's join code on one line with its label, in capitals as in Figma, and a share button
 * that opens the Android share sheet with a short text holding the code, so a member can send it by
 * WhatsApp, mail or any other app. The code is selectable so it can be copied, and the label and
 * the code are one node for screen readers, which read the label then the code.
 *
 * @param code the join code to show and share.
 */
@Composable
private fun JoinCodeRow(code: String) {
  val context = LocalContext.current
  val shareText = stringResource(R.string.event_details_share_join_code_text, code)
  Row(
      modifier =
          Modifier.fillMaxWidth()
              // The 48dp share button sets the height: 2dp keeps the row as tall as before it
              .padding(vertical = JoinCodeRowVerticalPadding)
              .semantics(mergeDescendants = true) {}
              .testTag(EventDetailsScreenTestTags.JOIN_CODE_ROW),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(JoinCodeRowSpacing),
  ) {
    Text(
        text = stringResource(R.string.event_details_join_code).uppercase(),
        modifier = Modifier.weight(1f),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
    )
    SelectionContainer {
      Text(
          text = code,
          modifier = Modifier.testTag(EventDetailsScreenTestTags.JOIN_CODE_VALUE),
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.headlineSmall,
          maxLines = 1,
          softWrap = false,
      )
    }
    IconButton(
        onClick = { context.startActivity(shareJoinCodeIntent(shareText)) },
        modifier = Modifier.testTag(EventDetailsScreenTestTags.JOIN_CODE_SHARE_BUTTON),
    ) {
      Icon(
          imageVector = Icons.Outlined.Share,
          contentDescription = stringResource(R.string.event_details_share_join_code),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/**
 * The share sheet for the join code: a chooser around a plain text [Intent.ACTION_SEND], so the
 * user picks the app that sends it.
 *
 * @param text the text to share, which holds the join code.
 * @return the chooser intent to start.
 */
internal fun shareJoinCodeIntent(text: String): Intent {
  val send =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
      }
  return Intent.createChooser(send, null)
}

/**
 * Top app bar containing the navigation button for leaving the details screen and, when [showMenu]
 * is true, the menu of the event: the edit item when [showEdit], and one red item, to delete the
 * event with an [onDeleteClicked] or else to leave it with an [onLeaveClicked].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventDetailsTopBar(
    onBack: () -> Unit,
    showMenu: Boolean,
    showEdit: Boolean,
    onEditClicked: () -> Unit,
    onDeleteClicked: (() -> Unit)?,
    onLeaveClicked: (() -> Unit)?,
) {
  TopAppBar(
      title = {},
      navigationIcon = {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag(EventDetailsScreenTestTags.BACK_BUTTON),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
        ) {
          Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(R.string.event_details_navigate_back),
              tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      },
      actions = {
        if (showMenu) {
          EditDeleteMenu(
              moreActionsDescription = stringResource(R.string.event_details_more_actions),
              moreActionsTag = EventDetailsScreenTestTags.MORE_ACTIONS_BUTTON,
              editLabel = stringResource(R.string.event_details_edit_event),
              editTag = EventDetailsScreenTestTags.EDIT_MENU_ITEM,
              onEdit = onEditClicked,
              delete =
                  if (onDeleteClicked != null) {
                    DeleteMenuItem(
                        label = stringResource(R.string.event_details_delete_event),
                        testTag = EventDetailsScreenTestTags.DELETE_MENU_ITEM,
                        onClick = onDeleteClicked,
                    )
                  } else if (onLeaveClicked != null) {
                    DeleteMenuItem(
                        label = stringResource(R.string.event_details_leave_event),
                        testTag = EventDetailsScreenTestTags.LEAVE_MENU_ITEM,
                        icon = Icons.AutoMirrored.Filled.Logout,
                        offlineReason = OfflineReason.LEAVE,
                        onClick = onLeaveClicked,
                    )
                  } else {
                    null
                  },
              showEdit = showEdit,
          )
        }
      },
      colors =
          TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
          ),
  )
}

/** The 'See tasks' button that opens the event's task list. */
@Composable
private fun EventDetailsBottomBar(onTasksButtonClicked: () -> Unit) {
  Button(
      onClick = onTasksButtonClicked,
      modifier =
          Modifier.fillMaxWidth()
              .padding(
                  start = PageHorizontalPadding,
                  top = SeeTasksButtonTopPadding,
                  end = PageHorizontalPadding,
                  bottom = SeeTasksButtonBottomPadding,
              )
              .height(SeeTasksButtonHeight)
              .testTag(EventDetailsScreenTestTags.SEE_TASKS_BUTTON),
      shape = RoundedCornerShape(SeeTasksButtonCornerRadius),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
  ) {
    Icon(
        imageVector = Icons.Outlined.TaskAlt,
        contentDescription = null,
        modifier = Modifier.size(IconSize),
    )
    Text(
        text = stringResource(R.string.event_details_see_tasks),
        modifier = Modifier.padding(start = SeeTasksLabelStartPadding),
        style = MaterialTheme.typography.labelLarge,
    )
  }
}

/** An id like the ones the repository generates, so the preview shows a realistic join code. */
private const val PREVIEW_EVENT_ID = "3f9a1c2e-7b4d-4e8a-9c15-d2a6b0f84e37"

private const val PREVIEW_OWNER_ID = "owner"

/** Twelve members like in Figma, with the owner listed last to show they are pinned first. */
private val previewMembers =
    listOf(
            "Sara" to "Keller",
            "Yann" to "Arnold",
            "Léa" to "Martin",
            "Noah" to "Dubois",
            "Emma" to "Favre",
            "Luca" to "Rossi",
            "Mia" to "Schmid",
            "Hugo" to "Bernard",
            "Jade" to "Morel",
            "Theo" to "Girard",
            "Zoé" to "Perret",
        )
        .mapIndexed { index, (name, surname) -> User("u$index", name = name, surname = surname) } +
        User(PREVIEW_OWNER_ID, name = "Olivia", surname = "Roy")

/** A role for every member but the owner, so that the members list shows each category. */
private val previewRoles =
    previewMembers
        .filter { it.uid != PREVIEW_OWNER_ID }
        .mapIndexed { index, user ->
          user.uid to
              Role.entries.filter { it != Role.OWNER }.reversed().let { it[index % it.size] }
        }
        .toMap()

/** What the owner of [previewEvent] can do in it. */
private val previewOwnerPermissions =
    EventDetailsPermissions(
        canEditEvent = true,
        canDeleteEvent = true,
        canSeeMembers = true,
        canSeeTasks = true,
        canManageRoles = true,
        canSeeAr = true,
    )

private fun previewEvent(): Event {
  val eventStartDate: ZonedDateTime =
      ZonedDateTime.of(2026, 10, 16, 10, 0, 0, 0, ZoneId.of("Europe/Zurich"))
  val eventEndDate: ZonedDateTime =
      ZonedDateTime.of(2026, 10, 18, 18, 0, 0, 0, ZoneId.of("Europe/Zurich"))

  return Event(
      eventId = PREVIEW_EVENT_ID,
      ownerId = PREVIEW_OWNER_ID,
      title = "Fête de l'Asso 2026",
      members = previewMembers,
      roles =
          previewMembers.associate {
            it.uid to if (it.uid == PREVIEW_OWNER_ID) Role.OWNER else previewRoles[it.uid]!!
          },
      startDate = eventStartDate,
      endDate = eventEndDate,
      location = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012)),
      description =
          "Our yearly association party by the lake. Three days of concerts, food stands and " +
              "games. Volunteers help with setup, bar shifts and cleanup.",
      tasks =
          List(
              size = 10,
              init = { index ->
                Task(
                    taskId = index.toString(),
                    eventId = PREVIEW_EVENT_ID,
                    title = "Task $index",
                    ownerId = PREVIEW_OWNER_ID,
                    completed = index % 2 == 0,
                )
              },
          ),
  )
}

@Preview
@Composable
internal fun EventDetailsScreenPreview() {
  AppTheme {
    EventDetailsContent(
        state =
            EventDetailsUIState(
                event = previewEvent(),
                permissions = EventDetailsPermissions(canSeeMembers = true, canSeeTasks = true),
            ),
        actions = EventDetailsActions(onBack = {}, onTasksButtonClicked = {}),
    )
  }
}

@Preview
@Composable
internal fun OwnerEventDetailsPreview() {
  AppTheme {
    EventDetailsContent(
        state = EventDetailsUIState(event = previewEvent(), permissions = previewOwnerPermissions),
        actions = EventDetailsActions(),
    )
  }
}

/** An event without a location, seen by its owner: the invitation to place it. */
@Preview
@Composable
internal fun EventDetailsNoLocationPreview() {
  AppTheme {
    EventDetailsContent(
        state =
            EventDetailsUIState(
                event = previewEvent().copy(location = null),
                permissions = previewOwnerPermissions,
            ),
        actions = EventDetailsActions(),
    )
  }
}

@Preview
@Composable
internal fun ClosedEventPreview() {
  AppTheme {
    EventDetailsContent(
        state =
            EventDetailsUIState(
                event = previewEvent().copy(closed = true),
                permissions = previewOwnerPermissions,
            ),
        actions = EventDetailsActions(onBack = {}, onTasksButtonClicked = {}),
    )
  }
}

/** The Members card with its list open. */
@Preview
@Composable
internal fun EventDetailsMembersListPreview() {
  AppTheme {
    Box(Modifier.fillMaxSize().padding(20.dp)) {
      MembersEntry(
          event = previewEvent(),
          state = EventDetailsUIState(permissions = previewOwnerPermissions),
          actions = EventDetailsActions(),
          startOpen = true,
      )
    }
  }
}

@Preview
@Composable
internal fun FetchErrorPreview() {
  AppTheme {
    EventDetailsContent(
        state = EventDetailsUIState(hasLoadError = true),
        actions = EventDetailsActions(onBack = {}, onTasksButtonClicked = {}),
    )
  }
}
