// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateLeft
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.placedobject.PLACED_OBJECT_NAME_MAX_LENGTH
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.components.states.FilterChip
import com.android.festivar.ui.theme.AppTheme
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay

/** How far one press on a turn button turns the layout, in degrees. */
const val LAYOUT_NUDGE_DEGREES = 5.0

/** How long the line about the last add or delete stays, in milliseconds. */
const val CHANGE_SHOWN_MILLIS = 3_000L

/** The most decimals a size is shown with: 1.8 m, but 6 m rather than 6.0 m. */
private const val SIZE_DECIMALS = 1

/** The space between the items of a row or a column of the controls. */
private val ItemSpacing = 8.dp

/** The space between the controls and the edges of the screen. */
private val EdgePadding = 12.dp

/** The space around a row of chips. */
private val ChipRowPadding = 8.dp

/** The width of the line of the loading mark. */
private val LoadingStrokeWidth = 2.dp

/** The space around the loading mark, inside its pill. */
private val LoadingPadding = 8.dp

/** The size of the loading mark. */
private val LoadingSize = 24.dp

/** The corner radius of the pills and the cards over the camera. */
private val CardCornerRadius = 16.dp

/** The space on each side of a notice, inside its pill. */
private val NoticeHorizontalPadding = 12.dp

/** The space above and below a notice, inside its pill. */
private val NoticeVerticalPadding = 8.dp

/** The size of an icon set before a text. */
private val SmallIconSize = 18.dp

/** The smallest height or size of something that can be tapped. */
private val MinTouchTargetSize = 48.dp

/** The space inside the anchor panel. */
private val PanelPadding = 12.dp

/** The space before the text of a pill or a card. */
private val CardStartPadding = 16.dp

/** The space after the cancel button of the adding hint. */
private val HintEndPadding = 8.dp

/** The space after the delete button of the selected card. */
private val CardEndPadding = 4.dp

/** The space above and below the content of the selected card. */
private val CardVerticalPadding = 8.dp

/** The space between the icon and the text of the "Add" button. */
private val IconTextGap = 8.dp

/** The space between a radio button and its label. */
private val RadioLabelGap = 12.dp

/** Test tags of the controls over the AR camera. */
object ArLayoutTestTags {
  const val LOADING = "arLayoutLoading"
  const val EMPTY = "arLayoutEmpty"
  const val EMPTY_EDITOR = "arLayoutEmptyEditor"
  const val OBJECTS_UNAVAILABLE = "arLayoutObjectsUnavailable"
  const val WRITE_FAILED = "arLayoutWriteFailed"
  const val CHANGE = "arLayoutChange"
  const val HEADING_UNKNOWN = "arLayoutHeadingUnknown"
  const val TRACKING_PROBLEM = "arLayoutTrackingProblem"
  const val COMPASS_UNRELIABLE = "arLayoutCompassUnreliable"
  const val SELECTED_CARD = "arLayoutSelectedCard"
  const val SELECTED_NAME = "arLayoutSelectedName"
  const val SELECTED_SIZE = "arLayoutSelectedSize"
  const val DELETE = "arLayoutDelete"
  const val DELETE_CONFIRM = "arLayoutDeleteConfirm"
  const val DELETE_DISMISS = "arLayoutDeleteDismiss"
  const val ADD = "arLayoutAdd"
  const val ADD_NAME = "arLayoutAddName"
  const val ADD_NAME_ERROR = "arLayoutAddNameError"
  const val ADD_CONFIRM = "arLayoutAddConfirm"
  const val ADD_DISMISS = "arLayoutAddDismiss"
  const val ADDING_HINT = "arLayoutAddingHint"
  const val CANCEL_ADD = "arLayoutCancelAdd"
  const val ANCHOR_PICKER = "arLayoutAnchorPicker"
  const val ANCHOR_ORIGIN = "arLayoutAnchorOrigin"
  const val ANCHOR_HINT = "arLayoutAnchorHint"
  const val REALIGN = "arLayoutRealign"
  const val CANCEL_REALIGN = "arLayoutCancelRealign"
  const val TURN_LEFT = "arLayoutTurnLeft"
  const val TURN_RIGHT = "arLayoutTurnRight"

  /** The filter chip of [kind]. */
  fun kindChip(kind: PlacedObjectKind) = "arLayoutKind_${kind.name}"

  /** The choice of [kind] in the dialog that adds an object. */
  fun addKind(kind: PlacedObjectKind) = "arLayoutAddKind_${kind.name}"

  /** The choice of the object [objectId] as what the anchor stands at. */
  fun anchorObject(objectId: String) = "arLayoutAnchor_$objectId"
}

/**
 * What the user can do on the layout over the camera, each passed on to the screen's owner.
 *
 * @property onKindToggled a filter chip of a kind was tapped.
 * @property onAddRequested a kind and a name were picked for a new object.
 * @property onAddCancelled the adding was cancelled.
 * @property onDeleteSelected the user confirmed that the selected object is to be deleted.
 * @property onAnchorReferenceChosen the user stands at this object, or at the origin of the site
 *   with `null`.
 * @property onHeadingNudged the layout is to be turned by this many degrees.
 * @property onRealignRequested the anchor is to be placed again.
 * @property onRealignCancelled the anchor is to stay where it is after all.
 * @property onChangeShown the line about the last add or delete was shown.
 * @property areas what the user can do on the areas of the event, in [ArAreaPicker].
 */
class ArLayoutActions(
    val onKindToggled: (PlacedObjectKind) -> Unit,
    val onAddRequested: (PlacedObjectKind, String) -> Unit,
    val onAddCancelled: () -> Unit,
    val onDeleteSelected: () -> Unit,
    val onAnchorReferenceChosen: (String?) -> Unit,
    val onHeadingNudged: (Double) -> Unit,
    val onRealignRequested: () -> Unit,
    val onRealignCancelled: () -> Unit,
    val onChangeShown: () -> Unit,
    val areas: ArAreaActions,
)

/** The name of this kind, as the user reads it. */
@StringRes
internal fun PlacedObjectKind.labelRes(): Int =
    when (this) {
      PlacedObjectKind.STAGE -> R.string.ar_kind_stage
      PlacedObjectKind.TENT -> R.string.ar_kind_tent
      PlacedObjectKind.TABLE -> R.string.ar_kind_table
      PlacedObjectKind.BAR -> R.string.ar_kind_bar
      PlacedObjectKind.BARRIER -> R.string.ar_kind_barrier
      PlacedObjectKind.OTHER -> R.string.ar_kind_other
    }

/** What the user is told to do about this problem. */
@StringRes
internal fun ArTrackingProblem.messageRes(): Int =
    when (this) {
      ArTrackingProblem.MOVING_TOO_FAST -> R.string.ar_tracking_too_fast
      ArTrackingProblem.TOO_DARK -> R.string.ar_tracking_too_dark
      ArTrackingProblem.TOO_FEW_DETAILS -> R.string.ar_tracking_too_few_details
      ArTrackingProblem.CAMERA_BUSY -> R.string.ar_tracking_camera_busy
      ArTrackingProblem.OTHER -> R.string.ar_tracking_lost
    }

/** [meters] as [locale] writes it, with at most one decimal and none when it is whole. */
internal fun formatMeters(meters: Double, locale: Locale): String =
    NumberFormat.getNumberInstance(locale)
        .apply { maximumFractionDigits = SIZE_DECIMALS }
        .format(meters)

/** The kinds that at least one of [objects] has, in the order of [PlacedObjectKind]. */
internal fun kindsWithObjects(objects: List<PlacedObject>): List<PlacedObjectKind> =
    PlacedObjectKind.entries.filter { kind -> objects.any { it.kind == kind } }

/** [input] without the spaces around it, or `null` when no object may have that name. */
internal fun objectNameToAdd(input: String): String? =
    input.trim().takeIf { it.isNotEmpty() && it.length <= PLACED_OBJECT_NAME_MAX_LENGTH }

/**
 * The controls drawn over the AR camera, without logic: what is loading or failed at the top, with
 * the filter chips, and at the bottom what the anchor stands at, the buttons that add, realign and
 * turn the layout, and the card of the selected object. The middle stays free for the camera.
 * Nothing is drawn while the message of a failure has the screen.
 *
 * The line about the last add or delete calls [ArLayoutActions.onChangeShown] once it was shown for
 * [CHANGE_SHOWN_MILLIS].
 */
@Composable
fun ArLayoutOverlay(state: ArUiState, actions: ArLayoutActions, modifier: Modifier = Modifier) {
  if (state.failed) return
  val onChangeShown by rememberUpdatedState(actions.onChangeShown)
  LaunchedEffect(state.lastChange) {
    if (state.lastChange != null) {
      delay(CHANGE_SHOWN_MILLIS)
      onChangeShown()
    }
  }
  Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
    ArLayoutTop(state, actions.onKindToggled, Modifier.align(Alignment.TopCenter))
    ArLayoutBottom(state, actions, Modifier.align(Alignment.BottomCenter))
  }
}

/** The chips of the kinds and the lines about loading, errors, the heading and the last change. */
@Composable
private fun ArLayoutTop(
    state: ArUiState,
    onKindToggled: (PlacedObjectKind) -> Unit,
    modifier: Modifier,
) {
  Column(
      verticalArrangement = Arrangement.spacedBy(ItemSpacing),
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = modifier.fillMaxWidth().padding(EdgePadding),
  ) {
    val kinds = kindsWithObjects(state.objects)
    if (kinds.isNotEmpty()) {
      Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(ItemSpacing),
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(ChipRowPadding),
        ) {
          kinds.forEach { kind ->
            FilterChip(
                label = stringResource(kind.labelRes()),
                selected = kind in state.kindFilter,
                onClick = { onKindToggled(kind) },
                modifier = Modifier.testTag(ArLayoutTestTags.kindChip(kind)),
            )
          }
        }
      }
    }
    state.trackingProblem?.let { ArTrackingNotice(it) }
    // Once the anchor is placed its heading is kept, and the compass no longer matters.
    if (state.compassUnreliable && state.canChooseAnchorReference) {
      ArNotice(
          Icons.Outlined.Explore,
          stringResource(R.string.ar_compass_unreliable),
          ArLayoutTestTags.COMPASS_UNRELIABLE,
      )
    }
    if (!state.objectsLoaded) ArLoading()
    if (state.objectsLoaded && state.objects.isEmpty() && !state.objectsUnavailable) {
      ArNotice(
          Icons.Outlined.Info,
          stringResource(R.string.ar_layout_empty),
          ArLayoutTestTags.EMPTY,
      )
      if (state.canEditLayout) {
        ArNotice(
            Icons.Outlined.Add,
            stringResource(
                if (state.anchorPlaced && !state.realigning) R.string.ar_layout_empty_editor_ready
                else R.string.ar_layout_empty_editor
            ),
            ArLayoutTestTags.EMPTY_EDITOR,
        )
      }
    }
    if (state.anchorPlaced && state.headingUnknown) {
      ArNotice(
          Icons.Outlined.ExploreOff,
          stringResource(R.string.ar_layout_heading_unknown),
          ArLayoutTestTags.HEADING_UNKNOWN,
      )
    }
    if (state.objectsUnavailable) {
      ArNotice(
          Icons.Outlined.ErrorOutline,
          stringResource(R.string.ar_layout_objects_unavailable),
          ArLayoutTestTags.OBJECTS_UNAVAILABLE,
      )
    }
    if (state.writeFailed) {
      ArNotice(
          Icons.Outlined.ErrorOutline,
          stringResource(R.string.ar_layout_write_failed),
          ArLayoutTestTags.WRITE_FAILED,
      )
    }
    state.lastChange?.let { change ->
      ArNotice(
          Icons.Outlined.CheckCircle,
          stringResource(
              when (change) {
                ArChange.ADDED -> R.string.ar_layout_added
                ArChange.DELETED -> R.string.ar_layout_deleted
              }
          ),
          ArLayoutTestTags.CHANGE,
      )
    }
  }
}

/** A small progress mark on a light pill, read out as the objects loading. */
@Composable
private fun ArLoading() {
  val description = stringResource(R.string.ar_layout_loading)
  Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
    CircularProgressIndicator(
        color = MaterialTheme.colorScheme.onSurface,
        strokeWidth = LoadingStrokeWidth,
        modifier =
            Modifier.padding(LoadingPadding)
                .size(LoadingSize)
                .testTag(ArLayoutTestTags.LOADING)
                .semantics { contentDescription = description },
    )
  }
}

/** Explains how to recover when ARCore loses tracking. */
@Composable
internal fun ArTrackingNotice(problem: ArTrackingProblem) {
  ArNotice(
      Icons.Outlined.WarningAmber,
      stringResource(problem.messageRes()),
      ArLayoutTestTags.TRACKING_PROBLEM,
  )
}

/** One line on an opaque pill, with [icon] before [text], tagged [tag] and read out when shown. */
@Composable
internal fun ArNotice(icon: ImageVector, text: String, tag: String) {
  Surface(
      shape = RoundedCornerShape(CardCornerRadius),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ItemSpacing),
        modifier =
            Modifier.padding(
                horizontal = NoticeHorizontalPadding,
                vertical = NoticeVerticalPadding,
            ),
    ) {
      Icon(icon, contentDescription = null, Modifier.size(SmallIconSize))
      Text(
          text,
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.testTag(tag).semantics { liveRegion = LiveRegionMode.Polite },
      )
    }
  }
}

/**
 * What sits at the bottom: what the anchor stands at while it can be chosen, the hint while an
 * object is added, the buttons once the anchor is placed, and the card of the selected object.
 */
@Composable
private fun ArLayoutBottom(state: ArUiState, actions: ArLayoutActions, modifier: Modifier) {
  Column(
      verticalArrangement = Arrangement.spacedBy(ItemSpacing),
      modifier = modifier.fillMaxWidth().padding(EdgePadding),
  ) {
    if (state.canChooseAnchorReference) ArAnchorPanel(state, actions)
    if (state.addingKind != null) ArAddingHint(actions.onAddCancelled)
    if (state.anchorPlaced) {
      Row(
          horizontalArrangement = Arrangement.spacedBy(ItemSpacing),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.align(Alignment.End),
      ) {
        if (state.canEditLayout && state.addingKind == null && !state.realigning) {
          ArAddButton(actions.onAddRequested)
        }
        if (!state.realigning) {
          Button(
              onClick = actions.onRealignRequested,
              modifier =
                  Modifier.heightIn(min = MinTouchTargetSize).testTag(ArLayoutTestTags.REALIGN),
          ) {
            Text(stringResource(R.string.ar_layout_realign))
          }
        }
        // A larger heading turns the layout counter-clockwise, to the left, as seen from above.
        ArRoundButton(
            onClick = { actions.onHeadingNudged(LAYOUT_NUDGE_DEGREES) },
            description = stringResource(R.string.ar_layout_turn_left),
            tag = ArLayoutTestTags.TURN_LEFT,
            icon = Icons.AutoMirrored.Outlined.RotateLeft,
        )
        ArRoundButton(
            onClick = { actions.onHeadingNudged(-LAYOUT_NUDGE_DEGREES) },
            description = stringResource(R.string.ar_layout_turn_right),
            tag = ArLayoutTestTags.TURN_RIGHT,
            icon = Icons.AutoMirrored.Outlined.RotateRight,
        )
      }
    }
    state.selectedObject?.let {
      ArSelectedCard(it, canDelete = state.canEditLayout, onDelete = actions.onDeleteSelected)
    }
  }
}

/**
 * Where the user is to stand before tapping the ground: a choice between the origin of the site and
 * each object, when there are objects, and a hint that names the place chosen. While the anchor is
 * placed again, a button cancels that.
 */
@Composable
private fun ArAnchorPanel(state: ArUiState, actions: ArLayoutActions) {
  Surface(
      shape = RoundedCornerShape(CardCornerRadius),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
        verticalArrangement = Arrangement.spacedBy(ItemSpacing),
        modifier = Modifier.padding(PanelPadding),
    ) {
      if (state.objects.isNotEmpty()) {
        Text(stringResource(R.string.ar_anchor_title), style = MaterialTheme.typography.labelLarge)
        Row(
            horizontalArrangement = Arrangement.spacedBy(ItemSpacing),
            modifier =
                Modifier.horizontalScroll(rememberScrollState())
                    .padding(vertical = ChipRowPadding)
                    .testTag(ArLayoutTestTags.ANCHOR_PICKER),
        ) {
          FilterChip(
              label = stringResource(R.string.ar_anchor_origin),
              selected = state.anchorReferenceId == null,
              onClick = { actions.onAnchorReferenceChosen(null) },
              modifier = Modifier.testTag(ArLayoutTestTags.ANCHOR_ORIGIN),
          )
          state.objects.forEach { placed ->
            FilterChip(
                label = placed.name,
                selected = placed.objectId == state.anchorReferenceId,
                onClick = { actions.onAnchorReferenceChosen(placed.objectId) },
                modifier = Modifier.testTag(ArLayoutTestTags.anchorObject(placed.objectId)),
            )
          }
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            state.anchorReference?.let { stringResource(R.string.ar_anchor_hint_object, it.name) }
                ?: stringResource(R.string.ar_anchor_hint_origin),
            style = MaterialTheme.typography.bodyMedium,
            modifier =
                Modifier.weight(1f).testTag(ArLayoutTestTags.ANCHOR_HINT).semantics {
                  liveRegion = LiveRegionMode.Polite
                },
        )
        if (state.realigning) {
          TextButton(
              onClick = actions.onRealignCancelled,
              modifier = Modifier.testTag(ArLayoutTestTags.CANCEL_REALIGN),
          ) {
            Text(stringResource(R.string.ar_layout_cancel))
          }
        }
      }
    }
  }
}

/** The hint while an object is added, with a button that cancels the adding. */
@Composable
private fun ArAddingHint(onAddCancelled: () -> Unit) {
  Surface(
      shape = RoundedCornerShape(CardCornerRadius),
      color = MaterialTheme.colorScheme.inverseSurface,
      contentColor = MaterialTheme.colorScheme.inverseOnSurface,
      modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = CardStartPadding, end = HintEndPadding),
    ) {
      Text(
          stringResource(R.string.ar_layout_adding_hint),
          style = MaterialTheme.typography.labelLarge,
          modifier =
              Modifier.weight(1f).testTag(ArLayoutTestTags.ADDING_HINT).semantics {
                liveRegion = LiveRegionMode.Polite
              },
      )
      TextButton(
          onClick = onAddCancelled,
          modifier = Modifier.testTag(ArLayoutTestTags.CANCEL_ADD),
      ) {
        Text(
            stringResource(R.string.ar_layout_cancel),
            color = MaterialTheme.colorScheme.inverseOnSurface,
        )
      }
    }
  }
}

/** A round 48 dp button on an opaque surface, read out as [description]. */
@Composable
private fun ArRoundButton(
    onClick: () -> Unit,
    description: String,
    tag: String,
    icon: ImageVector,
) {
  FilledIconButton(
      onClick = onClick,
      colors =
          IconButtonDefaults.filledIconButtonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface,
          ),
      modifier = Modifier.size(MinTouchTargetSize).testTag(tag),
  ) {
    Icon(icon, contentDescription = description)
  }
}

/** The "Add" button, which opens [ArAddDialog]. */
@Composable
private fun ArAddButton(onAddRequested: (PlacedObjectKind, String) -> Unit) {
  var open by rememberSaveable { mutableStateOf(false) }
  Button(
      onClick = { open = true },
      modifier = Modifier.heightIn(min = MinTouchTargetSize).testTag(ArLayoutTestTags.ADD),
  ) {
    Icon(Icons.Outlined.Add, contentDescription = null, Modifier.size(SmallIconSize))
    Text(stringResource(R.string.ar_layout_add), Modifier.padding(start = IconTextGap))
  }
  if (open) {
    ArAddDialog(
        onAdd = { kind, name ->
          open = false
          onAddRequested(kind, name)
        },
        onDismiss = { open = false },
    )
  }
}

/**
 * The choice of the kind and the name of a new object. A blank name is refused with a message, and
 * the name cannot grow past [PLACED_OBJECT_NAME_MAX_LENGTH].
 */
@Composable
private fun ArAddDialog(onAdd: (PlacedObjectKind, String) -> Unit, onDismiss: () -> Unit) {
  var kind by rememberSaveable { mutableStateOf(PlacedObjectKind.STAGE) }
  var name by rememberSaveable { mutableStateOf("") }
  var blank by rememberSaveable { mutableStateOf(false) }
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(stringResource(R.string.ar_layout_add_title)) },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          Column(Modifier.selectableGroup()) {
            PlacedObjectKind.entries.forEach { option ->
              Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier =
                      Modifier.fillMaxWidth()
                          .heightIn(min = MinTouchTargetSize)
                          .selectable(
                              selected = option == kind,
                              role = Role.RadioButton,
                              onClick = { kind = option },
                          )
                          .testTag(ArLayoutTestTags.addKind(option)),
              ) {
                RadioButton(selected = option == kind, onClick = null)
                Text(stringResource(option.labelRes()), Modifier.padding(start = RadioLabelGap))
              }
            }
          }
          OutlinedTextField(
              value = name,
              onValueChange = {
                name = it.take(PLACED_OBJECT_NAME_MAX_LENGTH)
                blank = false
              },
              label = { Text(stringResource(R.string.ar_layout_add_name)) },
              singleLine = true,
              isError = blank,
              supportingText =
                  if (blank) {
                    {
                      Text(
                          stringResource(R.string.ar_layout_add_name_blank),
                          Modifier.testTag(ArLayoutTestTags.ADD_NAME_ERROR),
                      )
                    }
                  } else null,
              modifier = Modifier.fillMaxWidth().testTag(ArLayoutTestTags.ADD_NAME),
          )
        }
      },
      confirmButton = {
        TextButton(
            onClick = {
              val valid = objectNameToAdd(name)
              if (valid == null) blank = true else onAdd(kind, valid)
            },
            modifier = Modifier.testTag(ArLayoutTestTags.ADD_CONFIRM),
        ) {
          Text(stringResource(R.string.ar_layout_add))
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag(ArLayoutTestTags.ADD_DISMISS)) {
          Text(stringResource(R.string.ar_layout_cancel))
        }
      },
  )
}

/**
 * The card of the selected object: its name and its size, and, when [canDelete], a delete button
 * that asks for a confirmation before [onDelete].
 */
@Composable
private fun ArSelectedCard(selected: PlacedObject, canDelete: Boolean, onDelete: () -> Unit) {
  val locale = LocalConfiguration.current.locales[0]
  var confirming by rememberSaveable { mutableStateOf(false) }
  Surface(
      shape = RoundedCornerShape(CardCornerRadius),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.fillMaxWidth().testTag(ArLayoutTestTags.SELECTED_CARD),
  ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.padding(
                start = CardStartPadding,
                end = CardEndPadding,
                top = CardVerticalPadding,
                bottom = CardVerticalPadding,
            ),
    ) {
      Column(Modifier.weight(1f)) {
        Text(
            selected.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(ArLayoutTestTags.SELECTED_NAME),
        )
        Text(
            stringResource(
                R.string.ar_layout_size,
                formatMeters(selected.widthMeters, locale),
                formatMeters(selected.depthMeters, locale),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(ArLayoutTestTags.SELECTED_SIZE),
        )
      }
      if (canDelete) {
        IconButton(
            onClick = { confirming = true },
            modifier = Modifier.testTag(ArLayoutTestTags.DELETE),
        ) {
          Icon(
              Icons.Outlined.Delete,
              contentDescription = stringResource(R.string.ar_layout_delete),
          )
        }
      }
    }
  }
  if (confirming) {
    FestivarConfirmDialog(
        title = stringResource(R.string.ar_layout_delete_title, selected.name),
        message = stringResource(R.string.ar_layout_delete_body),
        confirmText = stringResource(R.string.ar_layout_delete),
        dismissText = stringResource(R.string.ar_layout_cancel),
        onConfirm = {
          confirming = false
          onDelete()
        },
        onDismiss = { confirming = false },
        confirmModifier = Modifier.testTag(ArLayoutTestTags.DELETE_CONFIRM),
        dismissModifier = Modifier.testTag(ArLayoutTestTags.DELETE_DISMISS),
    )
  }
}

/** A stage and a tent, for the previews. */
private val PREVIEW_OBJECTS =
    listOf(
        PlacedObject(
            "stage",
            "e",
            "Main stage",
            PlacedObjectKind.STAGE,
            LocalPosition(0.0, 5.0),
            6.0,
            4.0,
            1.0,
            0.0,
        ),
        PlacedObject(
            "tent",
            "e",
            "Tent 1",
            PlacedObjectKind.TENT,
            LocalPosition(3.0, 0.0),
            3.0,
            3.0,
            2.5,
            0.0,
        ),
    )

/** Actions that do nothing, for the previews. */
internal val PREVIEW_ACTIONS =
    ArLayoutActions({}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, PREVIEW_AREA_ACTIONS)

/** Before the anchor: the user chooses that they stand at the stage. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArLayoutAnchoringPreview() {
  AppTheme {
    ArLayoutOverlay(
        ArUiState(
            phase = ArPhase.PLANE_FOUND,
            objects = PREVIEW_OBJECTS,
            objectsLoaded = true,
            anchorReferenceId = "stage",
        ),
        PREVIEW_ACTIONS,
    )
  }
}

/** The layout in place, with the stage selected by a user who may edit it. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArLayoutInPlacePreview() {
  AppTheme {
    ArLayoutOverlay(
        ArUiState(
            phase = ArPhase.ANCHOR_PLACED,
            objects = PREVIEW_OBJECTS,
            objectsLoaded = true,
            selectedObjectId = "stage",
            anchorHeadingDegrees = 0.0,
            canEditLayout = true,
            lastChange = ArChange.ADDED,
        ),
        PREVIEW_ACTIONS,
    )
  }
}

/** A tent being added. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArLayoutAddingPreview() {
  AppTheme {
    ArLayoutOverlay(
        ArUiState(
            phase = ArPhase.ANCHOR_PLACED,
            objects = PREVIEW_OBJECTS,
            objectsLoaded = true,
            anchorHeadingDegrees = 0.0,
            canEditLayout = true,
            addingKind = PlacedObjectKind.TENT,
        ),
        PREVIEW_ACTIONS,
    )
  }
}

/** A layout placed with no heading, seen by a user who may not edit it, after a failed save. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArLayoutHeadingUnknownPreview() {
  AppTheme {
    ArLayoutOverlay(
        ArUiState(
            phase = ArPhase.ANCHOR_PLACED,
            objects = PREVIEW_OBJECTS,
            objectsLoaded = true,
            writeFailed = true,
        ),
        PREVIEW_ACTIONS,
    )
  }
}

/** The objects still loading while the camera looks for the ground. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A, showSystemUi = true)
@Composable
internal fun ArLayoutLoadingPreview() {
  AppTheme { ArLayoutOverlay(ArUiState(), PREVIEW_ACTIONS) }
}
