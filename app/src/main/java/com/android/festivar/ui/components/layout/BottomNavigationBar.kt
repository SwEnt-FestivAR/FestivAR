// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Fable 5.1 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.android.festivar.R
import com.android.festivar.ui.theme.AppTheme

object BottomNavigationBarTestTags {
  const val BOTTOM_NAVIGATION_BAR = "bottomNavigationBar"

  fun getTestTagForTab(tab: NavigationTab): String = "navigationTab${tab.name}"

  fun getTestTagForSubScreen(subScreen: NavigationSubScreen): String =
      "navigationSubScreen${subScreen.name}"
}

/**
 * Top-level destinations shown as the items of the [BottomNavigationBar].
 *
 * @property label The string resource of the text shown under the icon.
 * @property icon The drawable of the icon.
 */
enum class NavigationTab(@StringRes val label: Int, @DrawableRes val icon: Int) {
  EVENTS(R.string.nav_events, R.drawable.ic_event),
  MY_TASKS(R.string.nav_my_tasks, R.drawable.ic_pennant),
  MY_CHATS(R.string.nav_my_chats, R.drawable.ic_forum),
  PROFILE(R.string.nav_profile, R.drawable.ic_person),
}

/**
 * Screens reached from a tab, shown nested in the [BottomNavigationBar]: the tab icon greys out and
 * a primary disc with the sub-screen icon sits on top of it. My chats and Profile have no
 * sub-screen.
 *
 * @property label The string resource of the screen name, read by accessibility services after the
 *   tab name.
 * @property icon The drawable of the icon on the primary disc.
 */
enum class NavigationSubScreen(@StringRes val label: Int, @DrawableRes val icon: Int) {
  /** The details of an event, under Events. */
  EVENT_DETAILS(R.string.nav_event_details, R.drawable.ic_info),
  /** The task board of an event, under Events. */
  EVENT_TASKS(R.string.nav_event_tasks, R.drawable.ic_task_alt),
  /** The details of a task, under Events or under My tasks. */
  TASK_DETAILS(R.string.nav_task_details, R.drawable.ic_task_details),
}

/** The radius of the rounded top corners of the bar. */
private val BarCornerRadius = 20.dp

/** The elevation of the bar's shadow. */
private val BarElevation = 6.dp

/** The height of the bar. */
private val BarHeight = 80.dp

/** The padding of the bar on its start, top and end sides. */
private val BarPadding = 8.dp

/** The padding of the bar on its bottom side. */
private val BarBottomPadding = 12.dp

/** The gap between the icon slot and the label of a tab. */
private val BarItemSpacing = 2.dp

/** The width of the icon slot of a tab. */
private val IconSlotWidth = 96.dp

/** The height of the icon slot of a tab. */
private val IconSlotHeight = 40.dp

/** The letter spacing of the label of a tab that is not selected. */
private val UnselectedLabelLetterSpacing = 0.01.em

/** The width of the pill behind the icon of the selected tab. */
private val PillWidth = 64.dp

/** The height of the pill behind the icon of the selected tab. */
private val PillHeight = 32.dp

/** The size of a tab icon. */
private val TabIconSize = 24.dp

/** The size of the grey circle behind the greyed tab icon. */
private val GreyedCircleSize = 36.dp

/** The start padding of the greyed tab icon in its circle. */
private val GreyedIconStartPadding = 6.dp

/** The size of the greyed tab icon. */
private val GreyedIconSize = 20.dp

/** The opacity of the greyed tab icon. */
private const val GREYED_ICON_ALPHA = 0.6f

/** How far the sub-screen disc overlaps the greyed tab icon. */
private val DiscOffsetX = (-6).dp

/** The size of the sub-screen disc. */
private val DiscSize = 40.dp

/** The elevation of the sub-screen disc's shadow. */
private val DiscElevation = 4.dp

/** The width of the ring around the sub-screen disc. */
private val DiscBorderWidth = 3.dp

/** The size of the sub-screen icon in its disc. */
private val DiscIconSize = 22.dp

/** The width of the hairline along the top of the bar. */
private val TopEdgeStrokeWidth = 1.dp

/** The angle where the arc of the top left corner starts. */
private const val TOP_LEFT_ARC_START_DEGREES = 180f

/** The angle where the arc of the top right corner starts. */
private const val TOP_RIGHT_ARC_START_DEGREES = 270f

/** The sweep of the arc of a rounded corner: a quarter turn. */
private const val CORNER_ARC_SWEEP_DEGREES = 90f

private val BarShape = RoundedCornerShape(topStart = BarCornerRadius, topEnd = BarCornerRadius)

/**
 * Bottom bar of the design, on the screens of the four tabs: the [selectedTab] has an `onPrimary`
 * icon on a primary pill and a bold label, the other ones are muted. On a sub-screen ([subScreen]
 * set) the selected tab keeps its bold label, its icon greys out and slides left, and a primary
 * disc with the sub-screen icon sits on top. Tapping a tab always reports it, so the caller decides
 * whether to open the tab or to go back to its start.
 *
 * @param selectedTab The tab of the screen currently shown.
 * @param onTabSelected Called with the tab the user tapped.
 * @param subScreen The sub-screen of [selectedTab] currently shown, or null on the start screen of
 *   the tab. My chats and Profile have no sub-screen.
 */
@Composable
fun BottomNavigationBar(
    selectedTab: NavigationTab,
    onTabSelected: (NavigationTab) -> Unit,
    modifier: Modifier = Modifier,
    subScreen: NavigationSubScreen? = null,
) {
  val edge = MaterialTheme.colorScheme.outlineVariant
  val barShadow = MaterialTheme.colorScheme.onSurface.copy(alpha = BarShadowAlpha)
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .shadow(
                  elevation = BarElevation,
                  shape = BarShape,
                  ambientColor = barShadow,
                  spotColor = barShadow,
              )
              .background(MaterialTheme.colorScheme.surface, BarShape)
              .drawBehind { drawTopEdge(edge) }
              .height(BarHeight)
              .padding(
                  start = BarPadding,
                  top = BarPadding,
                  end = BarPadding,
                  bottom = BarBottomPadding,
              )
              .testTag(BottomNavigationBarTestTags.BOTTOM_NAVIGATION_BAR)
  ) {
    NavigationTab.entries.forEach { tab ->
      val selected = tab == selectedTab
      BarItem(
          tab = tab,
          selected = selected,
          subScreen = subScreen.takeIf { selected },
          onClick = { onTabSelected(tab) },
          modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }
  }
}

/** One tab: the icon slot over the label, the whole column being the tap target. */
@Composable
private fun BarItem(
    tab: NavigationTab,
    selected: Boolean,
    subScreen: NavigationSubScreen?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val tabLabel = stringResource(tab.label)
  val description = subScreen?.let { "$tabLabel, ${stringResource(it.label)}" } ?: tabLabel
  Column(
      modifier =
          modifier
              .selectable(selected = selected, role = Role.Tab, onClick = onClick)
              .semantics { contentDescription = description }
              .testTag(BottomNavigationBarTestTags.getTestTagForTab(tab)),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(BarItemSpacing),
  ) {
    Box(
        modifier = Modifier.size(width = IconSlotWidth, height = IconSlotHeight),
        contentAlignment = Alignment.Center,
    ) {
      if (subScreen != null) NestedIcons(tab = tab, subScreen = subScreen)
      else RootIcon(tab = tab, selected = selected)
    }
    Text(
        text = tabLabel,
        style =
            MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = if (selected) 0.em else UnselectedLabelLetterSpacing,
            ),
        color =
            if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** The tab icon, on a primary pill when the tab is selected. */
@Composable
private fun RootIcon(tab: NavigationTab, selected: Boolean) {
  Box(
      modifier =
          Modifier.size(width = PillWidth, height = PillHeight)
              .background(
                  if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                  CircleShape,
              ),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        painter = painterResource(tab.icon),
        contentDescription = null,
        modifier = Modifier.size(TabIconSize),
        tint =
            if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** The greyed tab icon with the primary sub-screen disc overlapping its right side. */
@Composable
private fun NestedIcons(tab: NavigationTab, subScreen: NavigationSubScreen) {
  val discShadow = MaterialTheme.colorScheme.scrim.copy(alpha = DiscShadowAlpha)
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
        modifier =
            Modifier.size(GreyedCircleSize)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                .padding(start = GreyedIconStartPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
      Icon(
          painter = painterResource(tab.icon),
          contentDescription = null,
          modifier = Modifier.size(GreyedIconSize).alpha(GREYED_ICON_ALPHA),
          tint = MaterialTheme.colorScheme.onSurface,
      )
    }
    Box(
        modifier =
            Modifier.offset(x = DiscOffsetX)
                .size(DiscSize)
                .shadow(
                    elevation = DiscElevation,
                    shape = CircleShape,
                    ambientColor = discShadow,
                    spotColor = discShadow,
                )
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .border(DiscBorderWidth, MaterialTheme.colorScheme.surface, CircleShape)
                .testTag(BottomNavigationBarTestTags.getTestTagForSubScreen(subScreen)),
        contentAlignment = Alignment.Center,
    ) {
      Icon(
          painter = painterResource(subScreen.icon),
          contentDescription = null,
          modifier = Modifier.size(DiscIconSize),
          tint = MaterialTheme.colorScheme.onPrimary,
      )
    }
  }
}

/** Shadow strength of the design: the theme's onSurface at 6 percent under the bar. */
private const val BarShadowAlpha = 0.06f

/** Shadow strength of the design: the theme's scrim at 12 percent under the disc. */
private const val DiscShadowAlpha = 0.12f

/** The hairline along the top of the bar, following its rounded corners and nothing else. */
private fun DrawScope.drawTopEdge(color: Color) {
  val radius = BarCornerRadius.toPx()
  val stroke = TopEdgeStrokeWidth.toPx()
  val path =
      Path().apply {
        moveTo(0f, radius)
        arcTo(
            rect =
                Rect(
                    Offset(0f, 0f),
                    Size(radius * 2, radius * 2),
                ),
            startAngleDegrees = TOP_LEFT_ARC_START_DEGREES,
            sweepAngleDegrees = CORNER_ARC_SWEEP_DEGREES,
            forceMoveTo = false,
        )
        lineTo(size.width - radius, 0f)
        arcTo(
            rect =
                Rect(
                    Offset(size.width - radius * 2, 0f),
                    Size(radius * 2, radius * 2),
                ),
            startAngleDegrees = TOP_RIGHT_ARC_START_DEGREES,
            sweepAngleDegrees = CORNER_ARC_SWEEP_DEGREES,
            forceMoveTo = false,
        )
      }
  drawPath(path, color, style = Stroke(width = stroke))
}

@Preview(showBackground = true)
@Composable
internal fun BottomNavigationBarPreview() {
  AppTheme { BottomNavigationBar(selectedTab = NavigationTab.EVENTS, onTabSelected = {}) }
}

@Preview(showBackground = true)
@Composable
internal fun BottomNavigationBarEventTasksPreview() {
  AppTheme {
    BottomNavigationBar(
        selectedTab = NavigationTab.EVENTS,
        onTabSelected = {},
        subScreen = NavigationSubScreen.EVENT_TASKS,
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun BottomNavigationBarMyTaskDetailsPreview() {
  AppTheme {
    BottomNavigationBar(
        selectedTab = NavigationTab.MY_TASKS,
        onTabSelected = {},
        subScreen = NavigationSubScreen.TASK_DETAILS,
    )
  }
}
