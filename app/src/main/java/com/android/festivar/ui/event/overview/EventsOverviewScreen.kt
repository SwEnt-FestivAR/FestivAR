// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.event.overview

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingActionButtonElevation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.android.festivar.R
import com.android.festivar.model.event.Event
import com.android.festivar.model.map.Location
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.ui.components.datetime.formatEventDateAndLocation
import com.android.festivar.ui.components.layout.floatingShadow
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.offline.OfflineReason
import com.android.festivar.ui.components.offline.OnlineOnly
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.components.states.FilterChip
import com.android.festivar.ui.components.states.FilterEmptyMessage
import com.android.festivar.ui.components.states.NoticeSnackbar
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.theme.AppTheme
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/** The space between the chips, the hint and the list. */
private val ContentSpacing = 16.dp

/** The space above the chips. */
private val ContentTopPadding = 4.dp

/** The space between two filter chips. */
private val ChipSpacing = 8.dp

/** The horizontal space between the edges of the screen and the chips, hint and notice. */
private val ScreenHorizontalPadding = 20.dp

/** The corner radius of the buttons of the empty state. */
private val EmptyButtonCornerRadius = 12.dp

/** The horizontal space inside the buttons of the empty state. */
private val EmptyButtonHorizontalPadding = 12.dp

/** The border width of the outlined 'Join' button of the empty state. */
private val JoinButtonBorderWidth = 1.dp

/** The height of the buttons of the empty state. */
private val EmptyButtonHeight = 52.dp

/** The space between the icon and the label of a button of the empty state. */
private val EmptyButtonIconSpacing = 10.dp

/** The space between the buttons of the floating actions menu. */
private val ActionsMenuSpacing = 12.dp

/** The menu slides in and out over its height divided by this. */
private const val MENU_SLIDE_OFFSET_DIVISOR = 2

/** The corner radius of an event card. */
private val EventCardCornerRadius = 20.dp

/** The border width of an event card. */
private val EventCardBorderWidth = 1.dp

/** The height of the placeholder shown while the image loads or when it fails. */
private val ImagePlaceholderHeight = 150.dp

/** The size of the spinner shown while the image loads. */
private val ImageSpinnerSize = 24.dp

/** The stroke width of the spinner shown while the image loads. */
private val ImageSpinnerStrokeWidth = 2.dp

/** The most height the image of an event card takes. */
private val ImageMaxHeight = 200.dp

/** The space between the title and the details of an event card. */
private val EventCardTextSpacing = 6.dp

/** The space around the text of an event card. */
private val EventCardPadding = 16.dp

object EventsOverviewScreenTestTags {
  const val TITLE = "eventsOverviewTitle"
  const val ONGOING_CHIP = "ongoingEventsChip"
  const val UPCOMING_CHIP = "upcomingEventsChip"
  const val PAST_CHIP = "pastEventsChip"
  const val EVENT_LIST = "eventList"
  const val EVENT_ACTIONS_BUTTON = "eventActionsFab"
  const val CONNECT_ACCOUNT_HINT = "connectAccountHint"
  const val JOIN_EVENT_BUTTON = "joinEventFab"
  const val CREATE_EVENT_BUTTON = "createEventFab"
  const val NOTICE = "eventsOverviewNotice"
  const val NOTICE_DISMISS = "eventsOverviewNoticeDismiss"

  fun getTestTagForEventItem(event: Event): String = "eventItem${event.eventId}"
}

/** Why the user was sent back to the overview from an event they can no longer open. */
enum class EventsOverviewNotice(@StringRes val message: Int) {
  REMOVED_FROM_EVENT(R.string.events_overview_notice_removed),
  EVENT_GONE(R.string.events_overview_notice_gone),
}

/**
 * Screen showing the [Event] items of the user, split between ongoing, upcoming and past ones. The
 * [Event] items are fetched again every time the screen comes back to the front, e.g. after adding
 * a new one, and when the user pulls the list down, and again when the connection comes back.
 *
 * @param eventsOverviewViewModel The ViewModel providing the [Event] items.
 * @param onSelectEvent Called when the user clicks on an [Event] card.
 * @param onJoinEvent Called when the user clicks on the "Join" button.
 * @param onAddEvent Called when the user clicks on the "Create" button.
 * @param notice Why the user was sent back here, shown until dismissed; `null` shows nothing.
 * @param onNoticeDismissed Called when the user dismisses the [notice].
 */
@Composable
fun EventsOverviewScreen(
    eventsOverviewViewModel: EventsOverviewViewModel,
    onSelectEvent: (Event) -> Unit = {},
    onJoinEvent: () -> Unit = {},
    onAddEvent: () -> Unit = {},
    notice: EventsOverviewNotice? = null,
    onNoticeDismissed: () -> Unit = {},
) {
  val uiState by eventsOverviewViewModel.uiState.collectAsState()

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { eventsOverviewViewModel.refreshUIState() }
  // Back online, the events are fetched again, as they may have changed meanwhile. drop(1) skips
  // the value at the first composition, where ON_RESUME already fetches.
  val isOnline by rememberUpdatedState(LocalIsOnline.current)
  LaunchedEffect(eventsOverviewViewModel) {
    snapshotFlow { isOnline }
        .drop(1)
        .filter { it }
        .collect { eventsOverviewViewModel.refreshUIState() }
  }

  EventsOverviewContent(
      uiState = uiState,
      onSelectFilter = eventsOverviewViewModel::selectFilter,
      onRefresh = eventsOverviewViewModel::refreshUIState,
      onSelectEvent = onSelectEvent,
      onJoinEvent = onJoinEvent,
      onAddEvent = onAddEvent,
      notice = notice,
      onNoticeDismissed = onNoticeDismissed,
  )
}

/**
 * Stateless content of the [EventsOverviewScreen], displaying the given [uiState].
 *
 * @param uiState The state to display.
 * @param onSelectFilter Called when the user clicks on the "Ongoing", "Upcoming" or "Past" chip.
 * @param onRefresh Called when the user pulls the list down or clicks on "Retry".
 * @param onSelectEvent Called when the user clicks on an [Event] card.
 * @param onJoinEvent Called when the user clicks on the "Join" button.
 * @param onAddEvent Called when the user clicks on the "Create" button.
 * @param notice Why the user was sent back here, shown until dismissed; `null` shows nothing.
 * @param onNoticeDismissed Called when the user clicks on "Dismiss" in the [notice].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsOverviewContent(
    uiState: EventsOverviewUIState,
    onSelectFilter: (EventsFilter) -> Unit = {},
    onRefresh: () -> Unit = {},
    onSelectEvent: (Event) -> Unit = {},
    onJoinEvent: () -> Unit = {},
    onAddEvent: () -> Unit = {},
    notice: EventsOverviewNotice? = null,
    onNoticeDismissed: () -> Unit = {},
) {
  Scaffold(
      topBar = {
        TopAppBar(
            title = {
              Text(
                  text = stringResource(R.string.events_overview_title),
                  style = MaterialTheme.typography.titleLarge,
                  modifier = Modifier.testTag(EventsOverviewScreenTestTags.TITLE),
              )
            },
        )
      },
      floatingActionButton = {
        // The empty state has its own "Join" and "Create" buttons, the error state has none
        if (uiState.errorMsg != null || !uiState.hasNoEvents) {
          EventActionsMenu(
              canCreateEvent = uiState.canCreateEvent,
              onJoinEvent = onJoinEvent,
              onAddEvent = onAddEvent,
          )
        }
      },
      snackbarHost = {
        if (notice != null) {
          NoticeSnackbar(
              message = stringResource(notice.message),
              actionLabel = stringResource(R.string.action_dismiss),
              onAction = onNoticeDismissed,
              modifier =
                  Modifier.padding(horizontal = ScreenHorizontalPadding)
                      .testTag(EventsOverviewScreenTestTags.NOTICE),
              actionModifier = Modifier.testTag(EventsOverviewScreenTestTags.NOTICE_DISMISS),
          )
        }
      },
  ) { pd ->
    Column(
        verticalArrangement = Arrangement.spacedBy(ContentSpacing),
        modifier = Modifier.fillMaxSize().padding(pd).padding(top = ContentTopPadding),
    ) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(ChipSpacing),
          modifier = Modifier.padding(horizontal = ScreenHorizontalPadding),
      ) {
        FilterChip(
            label = stringResource(R.string.events_overview_chip_ongoing),
            count = uiState.ongoingEvents.size,
            selected = uiState.selectedFilter == EventsFilter.ONGOING,
            onClick = { onSelectFilter(EventsFilter.ONGOING) },
            modifier = Modifier.testTag(EventsOverviewScreenTestTags.ONGOING_CHIP),
        )
        FilterChip(
            label = stringResource(R.string.events_overview_chip_upcoming),
            count = uiState.upcomingEvents.size,
            selected = uiState.selectedFilter == EventsFilter.UPCOMING,
            onClick = { onSelectFilter(EventsFilter.UPCOMING) },
            modifier = Modifier.testTag(EventsOverviewScreenTestTags.UPCOMING_CHIP),
        )
        FilterChip(
            label = stringResource(R.string.events_overview_chip_past),
            count = uiState.pastEvents.size,
            selected = uiState.selectedFilter == EventsFilter.PAST,
            onClick = { onSelectFilter(EventsFilter.PAST) },
            modifier = Modifier.testTag(EventsOverviewScreenTestTags.PAST_CHIP),
        )
      }

      if (!uiState.canCreateEvent) {
        Text(
            text = stringResource(R.string.events_overview_connect_account_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier.padding(horizontal = ScreenHorizontalPadding)
                    .testTag(EventsOverviewScreenTestTags.CONNECT_ACCOUNT_HINT),
        )
      }

      RefreshableStateList(
          isLoading = uiState.isLoading,
          hasNoItems = uiState.hasNoEvents,
          errorMessage = uiState.errorMsg?.let { stringResource(it) },
          onRefresh = onRefresh,
          filterEmptyState = filterEmptyState(uiState),
          emptyState = {
            EmptyEventsState(
                canCreateEvent = uiState.canCreateEvent,
                onJoinEvent = onJoinEvent,
                onAddEvent = onAddEvent,
            )
          },
          modifier = Modifier.fillMaxSize(),
          // A new list state for each filter, so that switching filter starts back at the top
          listKey = uiState.selectedFilter,
          listTestTag = EventsOverviewScreenTestTags.EVENT_LIST,
      ) {
        items(uiState.shownEvents, key = { it.eventId }) { event ->
          EventItem(event = event, onClick = { onSelectEvent(event) })
        }
      }
    }
  }
}

/** The state shown when the selected tab has no event; null when it has some. */
private fun filterEmptyState(
    uiState: EventsOverviewUIState
): (@Composable LazyItemScope.() -> Unit)? {
  if (uiState.shownEvents.isNotEmpty()) return null
  val message =
      when (uiState.selectedFilter) {
        EventsFilter.ONGOING -> R.string.events_overview_no_ongoing
        EventsFilter.UPCOMING -> R.string.events_overview_no_upcoming
        EventsFilter.PAST -> R.string.events_overview_no_past
      }
  return { FilterEmptyMessage(stringResource(message)) }
}

/**
 * Empty state of the [EventsOverviewScreen], shown when the user has no [Event] at all. It offers
 * to join or to create one, both buttons sharing the width equally. The "Create" button is hidden
 * when [canCreateEvent] is `false`: the "Join" button then takes the whole width, and the subtitle
 * only offers to join an event. While the app is offline the "Join" button is greyed out, with a
 * message under it, as joining looks the event up on the server.
 */
@Composable
private fun EmptyEventsState(
    canCreateEvent: Boolean,
    onJoinEvent: () -> Unit,
    onAddEvent: () -> Unit,
) {
  val buttonShape = RoundedCornerShape(EmptyButtonCornerRadius)
  val buttonPadding = PaddingValues(horizontal = EmptyButtonHorizontalPadding)
  EmptyState(
      icon = R.drawable.ic_event,
      title = stringResource(R.string.events_overview_empty_title),
      subtitle =
          stringResource(
              if (canCreateEvent) R.string.events_overview_empty_subtitle
              else R.string.events_overview_empty_subtitle_join
          ),
  ) {
    OnlineOnly(modifier = Modifier.weight(1f), reason = OfflineReason.NEEDS_SERVER) { online ->
      OutlinedButton(
          onClick = onJoinEvent,
          enabled = online,
          shape = buttonShape,
          colors =
              ButtonDefaults.outlinedButtonColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                  contentColor = MaterialTheme.colorScheme.onSurface,
              ),
          border = BorderStroke(JoinButtonBorderWidth, MaterialTheme.colorScheme.outline),
          contentPadding = buttonPadding,
          modifier =
              Modifier.fillMaxWidth()
                  .height(EmptyButtonHeight)
                  .testTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON),
      ) {
        Icon(painter = painterResource(R.drawable.ic_groups), contentDescription = null)
        Spacer(modifier = Modifier.width(EmptyButtonIconSpacing))
        Text(
            text = stringResource(R.string.events_overview_join),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
      }
    }
    if (canCreateEvent) {
      Button(
          onClick = onAddEvent,
          shape = buttonShape,
          colors =
              ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          contentPadding = buttonPadding,
          modifier =
              Modifier.weight(1f)
                  .height(EmptyButtonHeight)
                  .testTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON),
      ) {
        Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
        Spacer(modifier = Modifier.width(EmptyButtonIconSpacing))
        Text(
            text = stringResource(R.string.events_overview_create),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
      }
    }
  }
}

/**
 * Floating "+" button of the [EventsOverviewScreen]. Clicking on it turns it into a close button
 * and shows the "Join" and "Create" buttons above it. The "Create" button is hidden when
 * [canCreateEvent] is `false`, and the description of the "+" button then only mentions joining.
 * While the app is offline the "Join" button is greyed out and does nothing, the menu stays open.
 */
@Composable
private fun EventActionsMenu(
    canCreateEvent: Boolean,
    onJoinEvent: () -> Unit,
    onAddEvent: () -> Unit,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  val isOnline = LocalIsOnline.current
  // The design has its own floating shadow instead of the Material elevation
  val elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
  val floatingShadow = Modifier.floatingShadow(MaterialTheme.colorScheme.onSurface)

  BackHandler(enabled = expanded) { expanded = false }

  Column(
      horizontalAlignment = Alignment.End,
      verticalArrangement = Arrangement.spacedBy(ActionsMenuSpacing),
  ) {
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn() + slideInVertically { it / MENU_SLIDE_OFFSET_DIVISOR },
        exit = fadeOut() + slideOutVertically { it / MENU_SLIDE_OFFSET_DIVISOR },
    ) {
      Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(ActionsMenuSpacing),
      ) {
        EventActionButton(
            label = stringResource(R.string.events_overview_join),
            icon = R.drawable.ic_groups,
            onClick = {
              expanded = false
              onJoinEvent()
            },
            elevation = elevation,
            modifier = floatingShadow.testTag(EventsOverviewScreenTestTags.JOIN_EVENT_BUTTON),
            enabled = isOnline,
        )
        if (canCreateEvent) {
          EventActionButton(
              label = stringResource(R.string.events_overview_create),
              icon = R.drawable.ic_add,
              onClick = {
                expanded = false
                onAddEvent()
              },
              elevation = elevation,
              modifier = floatingShadow.testTag(EventsOverviewScreenTestTags.CREATE_EVENT_BUTTON),
          )
        }
      }
    }
    FloatingActionButton(
        onClick = { expanded = !expanded },
        shape = CircleShape,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = elevation,
        modifier = floatingShadow.testTag(EventsOverviewScreenTestTags.EVENT_ACTIONS_BUTTON),
    ) {
      Icon(
          painter = painterResource(if (expanded) R.drawable.ic_close else R.drawable.ic_add),
          contentDescription =
              stringResource(
                  when {
                    expanded -> R.string.events_overview_close
                    canCreateEvent -> R.string.events_overview_actions
                    else -> R.string.events_overview_actions_join
                  }
              ),
      )
    }
  }
}

/**
 * Button of the [EventActionsMenu]: an [icon] followed by a [label]. When not [enabled] (Join while
 * offline) it is greyed out and does nothing.
 */
@Composable
private fun EventActionButton(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    elevation: FloatingActionButtonElevation,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  ExtendedFloatingActionButton(
      text = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
      icon = { Icon(painter = painterResource(icon), contentDescription = null) },
      // It has no enabled state: when disabled, the click is ignored, the colours are the disabled
      // ones of the form buttons, and accessibility services are told.
      onClick = { if (enabled) onClick() },
      shape = CircleShape,
      containerColor = if (enabled) colors.primary else colors.surfaceContainerHighest,
      contentColor = if (enabled) colors.onPrimary else colors.onSurface,
      elevation = elevation,
      modifier = modifier.semantics { if (!enabled) disabled() },
  )
}

/**
 * Card showing an [event]: its image viewer above the title (if present), then its days and
 * location.
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun EventItem(event: Event, onClick: () -> Unit) {
  val shape = RoundedCornerShape(EventCardCornerRadius)
  val hasImage = event.imageUrl.isNotBlank()
  Column(
      modifier =
          Modifier.testTag(EventsOverviewScreenTestTags.getTestTagForEventItem(event))
              .fillMaxWidth()
              .clip(shape)
              .background(MaterialTheme.colorScheme.surfaceContainerLowest)
              .border(EventCardBorderWidth, MaterialTheme.colorScheme.outlineVariant, shape)
              .clickable(onClick = onClick),
  ) {
    if (hasImage) {
      GlideImage(
          model = event.imageUrl,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          failure =
              placeholder {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(ImagePlaceholderHeight)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    contentAlignment = Alignment.Center,
                ) {
                  Icon(
                      imageVector = Icons.Outlined.Warning,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              },
          loading =
              placeholder {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(ImagePlaceholderHeight)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(
                      modifier = Modifier.size(ImageSpinnerSize),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      strokeWidth = ImageSpinnerStrokeWidth,
                  )
                }
              },
          modifier = Modifier.fillMaxWidth().heightIn(max = ImageMaxHeight),
      )
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(EventCardTextSpacing),
        modifier = Modifier.padding(EventCardPadding),
    ) {
      Text(
          text = event.title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
          text = formatEventDateAndLocation(event),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun EventsOverviewContentPreview() {
  val zone = ZoneId.of("Europe/Zurich")
  fun date(month: Int, day: Int, hour: Int) =
      ZonedDateTime.of(2026, month, day, hour, 0, 0, 0, zone)
  val upcomingEvents =
      listOf(
          Event(
              eventId = "1",
              ownerId = "owner-1",
              title = "Fête de l'Asso 2026",
              startDate = date(10, 16, 10),
              endDate = date(10, 18, 23),
              location = Location("Parc de Vidy, Lausanne", GeoPosition(46.5137, 6.6012)),
              imageUrl = "android.resource://com.android.festivar/drawable/app_logo",
          ),
          Event(
              eventId = "2",
              ownerId = "owner-2",
              title = "Soirée Jazz",
              startDate = date(11, 6, 19),
              endDate = date(11, 6, 23),
              location = Location("Salle Polyvalente", GeoPosition(46.5191, 6.5668)),
          ),
          Event(
              eventId = "3",
              ownerId = "owner-3",
              title = "Marché de Noël",
              startDate = date(12, 12, 10),
              endDate = date(12, 13, 20),
              location = Location("Place de la Riponne", GeoPosition(46.5232, 6.6337)),
          ),
      )
  val ongoingEvent =
      Event(
          eventId = "4",
          ownerId = "owner-4",
          title = "Concert au Lac",
          startDate = date(10, 8, 18),
          endDate = date(10, 8, 23),
      )
  val pastEvents =
      (5..12).map {
        Event(
            eventId = "$it",
            ownerId = "owner-$it",
            title = "Event $it",
            startDate = date(9, it, 10),
            endDate = date(9, it, 20),
        )
      }
  val uiState =
      EventsOverviewUIState(
          ongoingEvents = listOf(ongoingEvent),
          upcomingEvents = upcomingEvents,
          pastEvents = pastEvents,
          selectedFilter = EventsFilter.UPCOMING,
      )
  AppTheme { EventsOverviewContent(uiState = uiState) }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun EventsOverviewEmptyPreview() {
  AppTheme { EventsOverviewContent(uiState = EventsOverviewUIState()) }
}
