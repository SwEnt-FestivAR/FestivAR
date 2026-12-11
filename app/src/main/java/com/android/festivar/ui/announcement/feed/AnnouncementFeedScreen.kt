// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.announcement.feed

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.android.festivar.model.event.announcement.Announcement
import com.android.festivar.model.event.announcement.AnnouncementPriority
import com.android.festivar.ui.announcement.announcementPriorityLabelRes
import com.android.festivar.ui.announcement.announcementPriorityPillStyle
import com.android.festivar.ui.components.StatusPill
import com.android.festivar.ui.components.datetime.formatDate
import com.android.festivar.ui.components.datetime.formatTime
import com.android.festivar.ui.components.datetime.formatWeekday
import com.android.festivar.ui.components.layout.Hairline
import com.android.festivar.ui.components.layout.SectionLabel
import com.android.festivar.ui.components.layout.floatingShadow
import com.android.festivar.ui.components.offline.LocalIsOnline
import com.android.festivar.ui.components.states.EmptyState
import com.android.festivar.ui.components.states.FilterChip
import com.android.festivar.ui.components.states.FilterEmptyMessage
import com.android.festivar.ui.components.states.RefreshableStateList
import com.android.festivar.ui.theme.AppTheme
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/** Space between the filter chips and the announcement list. */
private val SectionSpacing = 16.dp

/** Space between the top bar and the feed. */
private val FeedTopPadding = 4.dp

/** Space between two filter chips, across and down. */
private val ChipSpacing = 8.dp

/** Horizontal padding of the filter chips. */
private val ChipsHorizontalPadding = 20.dp

/** Size of the pin icon of a pinned announcement. */
private val PinIconSize = 16.dp

/** Space between the pin icon and the pinned time. */
private val PinIconSpacing = 4.dp

/** Space between an announcement's header row and its title. */
private val HeaderToTitleSpacing = 8.dp

/** Space between an announcement's title and its content. */
private val TitleToContentSpacing = 4.dp

/** Space between an announcement's text and the hairline below it. */
private val TextToHairlineSpacing = 12.dp

object AnnouncementFeedScreenTestTags {
  const val BACK_BUTTON = "announcementFeedBackButton"
  const val TITLE = "announcementFeedTitle"
  const val ANNOUNCEMENT_LIST = "announcementFeedList"
  const val PINNED_HEADER = "announcementFeedPinnedHeader"
  const val ADD_ANNOUNCEMENT_FAB = "announcementFeedAddFab"

  fun filterChip(filter: AnnouncementFilter): String = "announcementFeedFilterChip${filter.name}"

  fun dateHeader(date: LocalDate): String = "announcementFeedDateHeader$date"

  fun announcementRow(announcement: Announcement): String =
      "announcementFeedRow${announcement.announcementId}"
}

/**
 * The string resource that starts the header of the announcements updated on [date]: "Today" or
 * "Yesterday" relative to [today], or `null` for an older day, which only shows its date.
 */
@StringRes
internal fun dateHeaderPrefixRes(date: LocalDate, today: LocalDate): Int? =
    when (date) {
      today -> R.string.announcement_feed_today
      today.minusDays(1) -> R.string.announcement_feed_yesterday
      else -> null
    }

/**
 * Screen showing the [Announcement] items of an event: the pinned ones first, then the others by
 * day, the most recent first. The chips at the top filter them by priority. The [Announcement]
 * items are fetched again every time the screen comes back to the front, e.g. after adding a new
 * one, and when the user pulls the list down, and again when the connection comes back.
 *
 * The add button is shown only to a user whose role may create announcements, and it is greyed out
 * while the app is offline. A user who may not see the announcements, e.g. one no longer a member
 * of the event, leaves the screen.
 *
 * @param viewModel The ViewModel providing the [Announcement] items and the user's permissions.
 * @param onBack Called when the user clicks on the back arrow, or when they may not see the
 *   announcements.
 * @param onAddAnnouncement Called when the user clicks on "Add announcement".
 * @param onSelectAnnouncement Called when the user clicks on an [Announcement].
 */
@Composable
fun AnnouncementFeedScreen(
    viewModel: AnnouncementFeedViewModel,
    onBack: () -> Unit,
    onAddAnnouncement: () -> Unit,
    onSelectAnnouncement: (Announcement) -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsState()

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshUIState() }
  // Back online, the feed is fetched again, as it may have changed meanwhile. drop(1) skips the
  // value at the first composition, where ON_RESUME already fetches.
  val isOnline by rememberUpdatedState(LocalIsOnline.current)
  LaunchedEffect(viewModel) {
    snapshotFlow { isOnline }.drop(1).filter { it }.collect { viewModel.refreshUIState() }
  }
  val canSeeAnnouncements = uiState.permissions.canSeeAnnouncements
  LaunchedEffect(canSeeAnnouncements) { if (!canSeeAnnouncements) onBack() }

  AnnouncementFeedContent(
      uiState = uiState,
      canAddAnnouncement = uiState.permissions.canCreateAnnouncement,
      onSelectFilter = viewModel::selectFilter,
      onRefresh = viewModel::refreshUIState,
      onBack = onBack,
      onAddAnnouncement = onAddAnnouncement,
      onSelectAnnouncement = onSelectAnnouncement,
  )
}

/**
 * Stateless content of the [AnnouncementFeedScreen], displaying the given [uiState].
 *
 * @param uiState The state to display.
 * @param canAddAnnouncement Whether the user may add an announcement, which shows the add button.
 * @param today The day the "Today" and "Yesterday" headers are relative to.
 * @param onSelectFilter Called when the user clicks on a priority chip.
 * @param onRefresh Called when the user pulls the list down or clicks on "Retry".
 * @param onBack Called when the user clicks on the back arrow.
 * @param onAddAnnouncement Called when the user clicks on "Add announcement".
 * @param onSelectAnnouncement Called when the user clicks on an [Announcement].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnouncementFeedContent(
    uiState: AnnouncementFeedUIState,
    canAddAnnouncement: Boolean,
    today: LocalDate = LocalDate.now(),
    onSelectFilter: (AnnouncementFilter) -> Unit = {},
    onRefresh: () -> Unit = {},
    onBack: () -> Unit = {},
    onAddAnnouncement: () -> Unit = {},
    onSelectAnnouncement: (Announcement) -> Unit = {},
) {
  // Read once: each one is computed from the whole state on every access
  val shownPinned = uiState.shownPinnedAnnouncements
  val shownSections = uiState.shownSections
  val counts = uiState.counts

  Scaffold(
      topBar = {
        TopAppBar(
            navigationIcon = {
              IconButton(
                  onClick = onBack,
                  modifier = Modifier.testTag(AnnouncementFeedScreenTestTags.BACK_BUTTON),
                  colors =
                      IconButtonDefaults.iconButtonColors(
                          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                      ),
              ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.announcement_feed_navigate_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
              }
            },
            title = {
              Text(
                  text = stringResource(R.string.announcement_feed_title),
                  style = MaterialTheme.typography.titleLarge,
                  modifier = Modifier.testTag(AnnouncementFeedScreenTestTags.TITLE),
              )
            },
        )
      },
      floatingActionButton = {
        if (canAddAnnouncement) AddAnnouncementButton(onClick = onAddAnnouncement)
      },
  ) { pd ->
    Column(
        verticalArrangement = Arrangement.spacedBy(SectionSpacing),
        modifier = Modifier.fillMaxSize().padding(pd).padding(top = FeedTopPadding),
    ) {
      // Wraps onto a second line if the chips don't fit, e.g. on a narrow phone or with long
      // translations, so that none of them is cut off by the edge of the screen
      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(ChipSpacing),
          verticalArrangement = Arrangement.spacedBy(ChipSpacing),
          modifier = Modifier.fillMaxWidth().padding(horizontal = ChipsHorizontalPadding),
      ) {
        chipOrder.forEach { filter ->
          FilterChip(
              label = filterLabel(filter),
              count = counts[filter],
              selected = uiState.selectedFilter == filter,
              onClick = { onSelectFilter(filter) },
              modifier = Modifier.testTag(AnnouncementFeedScreenTestTags.filterChip(filter)),
          )
        }
      }

      RefreshableStateList(
          isLoading = uiState.isLoading,
          hasNoItems = uiState.hasNoAnnouncements,
          errorMessage = uiState.errorMsg?.let { stringResource(it) },
          onRefresh = onRefresh,
          filterEmptyState =
              if (shownPinned.isEmpty() && shownSections.isEmpty()) {
                { FilterEmptyMessage(stringResource(R.string.announcement_feed_filter_empty)) }
              } else null,
          emptyState = {
            EmptyState(
                icon = R.drawable.ic_notifications,
                title = stringResource(R.string.announcement_feed_empty_title),
                subtitle = stringResource(R.string.announcement_feed_empty_subtitle),
            )
          },
          modifier = Modifier.fillMaxSize(),
          // A new list state for each filter, so that switching filter starts back at the top
          listKey = uiState.selectedFilter,
          listTestTag = AnnouncementFeedScreenTestTags.ANNOUNCEMENT_LIST,
      ) {
        if (shownPinned.isNotEmpty()) {
          item(key = "pinnedHeader") {
            SectionLabel(
                text = stringResource(R.string.announcement_feed_pinned),
                modifier = Modifier.testTag(AnnouncementFeedScreenTestTags.PINNED_HEADER),
            )
          }
          announcementRows(shownPinned, onSelectAnnouncement)
        }
        shownSections.forEach { section ->
          item(key = "date${section.date}") {
            SectionLabel(
                text = dateHeader(section.date, today),
                modifier =
                    Modifier.testTag(AnnouncementFeedScreenTestTags.dateHeader(section.date)),
            )
          }
          announcementRows(section.announcements, onSelectAnnouncement)
        }
      }
    }
  }
}

/** One item per announcement of [announcements], keyed by its id. */
private fun LazyListScope.announcementRows(
    announcements: List<Announcement>,
    onSelectAnnouncement: (Announcement) -> Unit,
) {
  items(announcements, key = { "announcement${it.announcementId}" }) { announcement ->
    AnnouncementRow(announcement = announcement, onClick = { onSelectAnnouncement(announcement) })
  }
}

/**
 * The order of the filter chips: "All" first, then the priorities from the most urgent. Set here
 * rather than by the order of [AnnouncementFilter], which belongs to the ViewModel.
 */
private val chipOrder =
    listOf(
        AnnouncementFilter.ALL,
        AnnouncementFilter.URGENT,
        AnnouncementFilter.WARNING,
        AnnouncementFilter.INFO,
    )

/**
 * The label of the chip of [filter]. Shorter than the priority names of the pills, so that the four
 * chips fit on one line in every language.
 */
@Composable
private fun filterLabel(filter: AnnouncementFilter): String =
    stringResource(
        when (filter) {
          AnnouncementFilter.ALL -> R.string.announcement_feed_filter_all
          AnnouncementFilter.URGENT -> R.string.announcement_feed_filter_urgent
          AnnouncementFilter.WARNING -> R.string.announcement_feed_filter_warning
          AnnouncementFilter.INFO -> R.string.announcement_feed_filter_info
        }
    )

/** The header of the announcements updated on [date], e.g. "Today · Sat 17 Oct" or "Thu 15 Oct". */
@Composable
private fun dateHeader(date: LocalDate, today: LocalDate): String {
  val formatted = formatDate(date)
  return dateHeaderPrefixRes(date, today)?.let { stringResource(it, formatted) } ?: formatted
}

/**
 * Row showing an [announcement]: its priority and time, then its title and content, above a
 * hairline. A pinned announcement has no date header above it, so it shows a pin and its weekday
 * before its time.
 */
@Composable
private fun AnnouncementRow(announcement: Announcement, onClick: () -> Unit) {
  val time = formatTime(announcement.updatedAt.toLocalTime())
  Column(
      modifier =
          Modifier.fillMaxWidth()
              .testTag(AnnouncementFeedScreenTestTags.announcementRow(announcement))
              .clickable(onClick = onClick)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      StatusPill(
          label = stringResource(announcementPriorityLabelRes(announcement.priority)),
          style = announcementPriorityPillStyle(announcement.priority),
      )
      Spacer(modifier = Modifier.weight(1f))
      if (announcement.pinned) {
        Icon(
            painter = painterResource(R.drawable.ic_push_pin),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(PinIconSize),
        )
        Spacer(modifier = Modifier.width(PinIconSpacing))
        Text(
            text =
                stringResource(
                    R.string.announcement_feed_pinned_time,
                    formatWeekday(announcement.updatedAt.toLocalDate()),
                    time,
                ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Text(
            text = time,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
    Spacer(modifier = Modifier.height(HeaderToTitleSpacing))
    Text(
        text = announcement.title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    if (announcement.content.isNotBlank()) {
      Spacer(modifier = Modifier.height(TitleToContentSpacing))
      Text(
          text = announcement.content,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.height(TextToHairlineSpacing))
    Hairline()
  }
}

/**
 * Floating "Add announcement" button, with the design's own shadow like the events overview. While
 * the app is offline it is greyed out and does nothing.
 */
@Composable
private fun AddAnnouncementButton(onClick: () -> Unit) {
  val enabled = LocalIsOnline.current
  val colors = MaterialTheme.colorScheme
  ExtendedFloatingActionButton(
      text = {
        Text(
            text = stringResource(R.string.announcement_feed_add),
            style = MaterialTheme.typography.labelLarge,
        )
      },
      icon = { Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null) },
      onClick = { if (enabled) onClick() },
      shape = CircleShape,
      // Offline: the disabled colours of the announcement forms' button (Figma), and no click.
      containerColor = if (enabled) colors.primary else colors.surfaceContainerHighest,
      contentColor = if (enabled) colors.onPrimary else colors.onSurface,
      elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
      modifier =
          Modifier.floatingShadow(colors.onSurface)
              .semantics { if (!enabled) disabled() }
              .testTag(AnnouncementFeedScreenTestTags.ADD_ANNOUNCEMENT_FAB),
  )
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun AnnouncementFeedContentPreview() {
  val zone = ZoneId.of("Europe/Zurich")
  fun at(day: Int, hour: Int, minute: Int) =
      ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, zone)
  fun announcement(
      id: String,
      title: String,
      content: String,
      priority: AnnouncementPriority,
      updatedAt: ZonedDateTime,
      pinned: Boolean = false,
  ) = Announcement(id, title, "u0", content, priority, updatedAt, pinned = pinned)
  val uiState =
      AnnouncementFeedUIState(
          pinnedAnnouncements =
              listOf(
                  announcement(
                      "1",
                      "Gates and opening hours",
                      "Main gate opens at 10:00, north gate at 12:00.",
                      AnnouncementPriority.INFO,
                      at(16, 9, 0),
                      pinned = true,
                  )
              ),
          sections =
              listOf(
                  AnnouncementFeedSection(
                      LocalDate.of(2026, 10, 17),
                      listOf(
                          announcement(
                              "2",
                              "Stage B is closed",
                              "Strong wind on the hill. Send everyone to the north gate.",
                              AnnouncementPriority.URGENT,
                              at(17, 14, 2),
                          ),
                          announcement(
                              "3",
                              "Headliner moved to 21:30",
                              "The band's van is late.",
                              AnnouncementPriority.WARNING,
                              at(17, 11, 30),
                          ),
                      ),
                  ),
                  AnnouncementFeedSection(
                      LocalDate.of(2026, 10, 16),
                      listOf(
                          announcement(
                              "4",
                              "Lost and found",
                              "A blue backpack was left at the entrance.",
                              AnnouncementPriority.INFO,
                              at(16, 16, 5),
                          )
                      ),
                  ),
              ),
      )
  AppTheme {
    AnnouncementFeedContent(
        uiState = uiState,
        canAddAnnouncement = true,
        today = LocalDate.of(2026, 10, 17),
    )
  }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915)
@Composable
internal fun AnnouncementFeedEmptyPreview() {
  AppTheme {
    AnnouncementFeedContent(uiState = AnnouncementFeedUIState(), canAddAnnouncement = true)
  }
}
