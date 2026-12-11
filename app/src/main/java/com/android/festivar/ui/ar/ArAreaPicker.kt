// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.festivar.R
import com.android.festivar.model.map.area.SITE_AREA_NAME_MAX_LENGTH
import com.android.festivar.model.map.area.SiteArea
import com.android.festivar.ui.components.dialogs.FestivarConfirmDialog
import com.android.festivar.ui.theme.AppTheme
import kotlinx.coroutines.delay

/** Test tags of the choice of the area over the AR camera. */
object ArAreaTestTags {
  const val PICKER = "arAreaPicker"
  const val CURRENT = "arAreaCurrent"
  const val DEFAULT = "arAreaDefault"
  const val NEW = "arAreaNew"
  const val NAME = "arAreaName"
  const val NAME_ERROR = "arAreaNameError"
  const val NAME_CONFIRM = "arAreaNameConfirm"
  const val NAME_DISMISS = "arAreaNameDismiss"
  const val DELETE_CONFIRM = "arAreaDeleteConfirm"
  const val DELETE_DISMISS = "arAreaDeleteDismiss"
  const val REMOVED = "arAreaRemoved"

  /** The choice of the area [areaId] in the list. */
  fun area(areaId: String) = "arArea_$areaId"

  /** The button that renames the area [areaId]. */
  fun rename(areaId: String) = "arAreaRename_$areaId"

  /** The button that deletes the area [areaId]. */
  fun delete(areaId: String) = "arAreaDelete_$areaId"
}

/**
 * What the user can do on the areas of the event, each passed on to the screen's owner.
 *
 * @property onAreaChosen the user stands in this area, or in the default area with `null`.
 * @property onAreaCreated a name was given to a new area.
 * @property onAreaRenamed a new name was given to the area of this identifier.
 * @property onAreaDeleted the user confirmed that the area of this identifier is to be deleted.
 * @property onAreaRemovedShown the line about the area shown being deleted was shown.
 */
class ArAreaActions(
    val onAreaChosen: (String?) -> Unit,
    val onAreaCreated: (String) -> Unit,
    val onAreaRenamed: (String, String) -> Unit,
    val onAreaDeleted: (String) -> Unit,
    val onAreaRemovedShown: () -> Unit,
)

/** What the user is told about a name that [ArUiState.areaNameError] refused. */
@Composable
private fun AreaNameError.message(): String =
    when (this) {
      AreaNameError.BLANK -> stringResource(R.string.ar_area_name_blank)
      AreaNameError.TOO_LONG ->
          pluralStringResource(
              R.plurals.ar_area_name_too_long,
              SITE_AREA_NAME_MAX_LENGTH,
              SITE_AREA_NAME_MAX_LENGTH,
          )
      AreaNameError.TAKEN -> stringResource(R.string.ar_area_name_taken)
    }

/**
 * The area the user stands in, on a pill over the camera, which opens the list of the areas of the
 * event: the default area first, then the others. A user who may edit the layout can also create,
 * rename and delete an area there; another user only chooses. Nothing is drawn for a user who could
 * only choose the default area. When the area shown was deleted, a line says so, and calls
 * [ArAreaActions.onAreaRemovedShown] once it was shown for [CHANGE_SHOWN_MILLIS].
 */
@Composable
fun ArAreaPicker(state: ArUiState, actions: ArAreaActions, modifier: Modifier = Modifier) {
  val onRemovedShown by rememberUpdatedState(actions.onAreaRemovedShown)
  LaunchedEffect(state.areaRemoved) {
    if (state.areaRemoved) {
      delay(CHANGE_SHOWN_MILLIS)
      onRemovedShown()
    }
  }
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (state.areas.isNotEmpty() || state.canEditLayout) ArAreaMenu(state, actions)
    if (state.areaRemoved) {
      ArNotice(
          Icons.Outlined.Info,
          stringResource(R.string.ar_area_removed),
          ArAreaTestTags.REMOVED,
      )
    }
  }
}

/** The pill with the name of the area shown, and the list it opens. */
@Composable
private fun ArAreaMenu(state: ArUiState, actions: ArAreaActions) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  var creating by rememberSaveable { mutableStateOf(false) }
  var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
  var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
  val currentName = state.selectedArea?.name ?: stringResource(R.string.ar_area_default)
  val description = stringResource(R.string.ar_area_picker, currentName)
  Box {
    Surface(
        onClick = { expanded = true },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.heightIn(min = 48.dp).testTag(ArAreaTestTags.PICKER).semantics {
              contentDescription = description
            },
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
      ) {
        Icon(Icons.Outlined.Place, contentDescription = null, Modifier.size(18.dp))
        Text(
            currentName,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp).testTag(ArAreaTestTags.CURRENT),
        )
        Icon(Icons.Outlined.ExpandMore, contentDescription = null, Modifier.size(18.dp))
      }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      ArAreaItem(
          name = stringResource(R.string.ar_area_default),
          selected = state.selectedAreaId == null,
          tag = ArAreaTestTags.DEFAULT,
          onClick = {
            expanded = false
            actions.onAreaChosen(null)
          },
      )
      state.areas.forEach { area ->
        ArAreaItem(
            name = area.name,
            selected = area.areaId == state.selectedAreaId,
            tag = ArAreaTestTags.area(area.areaId),
            onClick = {
              expanded = false
              actions.onAreaChosen(area.areaId)
            },
            editActions =
                if (state.canEditLayout) {
                  {
                    IconButton(
                        onClick = {
                          expanded = false
                          renamingId = area.areaId
                        },
                        modifier = Modifier.testTag(ArAreaTestTags.rename(area.areaId)),
                    ) {
                      Icon(
                          Icons.Outlined.Edit,
                          contentDescription = stringResource(R.string.ar_area_rename, area.name),
                      )
                    }
                    IconButton(
                        onClick = {
                          expanded = false
                          deletingId = area.areaId
                        },
                        modifier = Modifier.testTag(ArAreaTestTags.delete(area.areaId)),
                    ) {
                      Icon(
                          Icons.Outlined.Delete,
                          contentDescription = stringResource(R.string.ar_area_delete, area.name),
                      )
                    }
                  }
                } else null,
        )
      }
      if (state.canEditLayout) {
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ar_area_new)) },
            leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            onClick = {
              expanded = false
              creating = true
            },
            modifier = Modifier.testTag(ArAreaTestTags.NEW),
        )
      }
    }
  }
  if (creating) {
    ArAreaNameDialog(
        title = stringResource(R.string.ar_area_new),
        confirmText = stringResource(R.string.ar_area_create),
        initial = "",
        errorOf = { state.areaNameError(it) },
        onConfirm = { name ->
          creating = false
          actions.onAreaCreated(name)
        },
        onDismiss = { creating = false },
    )
  }
  state.areas
      .firstOrNull { it.areaId == renamingId }
      ?.let { area ->
        ArAreaNameDialog(
            title = stringResource(R.string.ar_area_rename, area.name),
            confirmText = stringResource(R.string.ar_area_save),
            initial = area.name,
            errorOf = { state.areaNameError(it, area.areaId) },
            onConfirm = { name ->
              renamingId = null
              actions.onAreaRenamed(area.areaId, name)
            },
            onDismiss = { renamingId = null },
        )
      }
  state.areas
      .firstOrNull { it.areaId == deletingId }
      ?.let { area ->
        ArAreaDeleteDialog(
            area = area,
            objectCount = state.objectCountIn(area.areaId),
            onConfirm = {
              deletingId = null
              actions.onAreaDeleted(area.areaId)
            },
            onDismiss = { deletingId = null },
        )
      }
}

/** One area in the list: its name, a mark when it is the one shown, and [editActions] after it. */
@Composable
private fun ArAreaItem(
    name: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    editActions: (@Composable () -> Unit)? = null,
) {
  DropdownMenuItem(
      text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
      leadingIcon = {
        // The mark keeps its room when it is not there, so that the names stay in one column.
        Box(Modifier.size(24.dp)) {
          if (selected) Icon(Icons.Outlined.Check, contentDescription = null)
        }
      },
      trailingIcon = editActions?.let { { Row { it() } } },
      onClick = onClick,
      modifier = Modifier.testTag(tag),
  )
}

/**
 * The name of a new or renamed area, refused with the message of [errorOf] when it is blank or
 * taken, and cut at [SITE_AREA_NAME_MAX_LENGTH] characters as it is typed, as in the dialog that
 * adds an object.
 */
@Composable
private fun ArAreaNameDialog(
    title: String,
    confirmText: String,
    initial: String,
    errorOf: (String) -> AreaNameError?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
  var name by rememberSaveable { mutableStateOf(initial) }
  var error by rememberSaveable { mutableStateOf<AreaNameError?>(null) }
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(title) },
      text = {
        OutlinedTextField(
            value = name,
            onValueChange = {
              name = it.take(SITE_AREA_NAME_MAX_LENGTH)
              error = null
            },
            label = { Text(stringResource(R.string.ar_layout_add_name)) },
            singleLine = true,
            isError = error != null,
            supportingText =
                error?.let { shown ->
                  { Text(shown.message(), Modifier.testTag(ArAreaTestTags.NAME_ERROR)) }
                },
            modifier = Modifier.fillMaxWidth().testTag(ArAreaTestTags.NAME),
        )
      },
      confirmButton = {
        TextButton(
            onClick = {
              val found = errorOf(name)
              if (found == null) onConfirm(name) else error = found
            },
            modifier = Modifier.testTag(ArAreaTestTags.NAME_CONFIRM),
        ) {
          Text(confirmText)
        }
      },
      dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag(ArAreaTestTags.NAME_DISMISS)) {
          Text(stringResource(R.string.ar_layout_cancel))
        }
      },
  )
}

/** Asks before deleting [area], and says how many objects go with it. */
@Composable
private fun ArAreaDeleteDialog(
    area: SiteArea,
    objectCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  FestivarConfirmDialog(
      title = stringResource(R.string.ar_layout_delete_title, area.name),
      message =
          if (objectCount == 0) stringResource(R.string.ar_area_delete_empty)
          else pluralStringResource(R.plurals.ar_area_delete_objects, objectCount, objectCount),
      confirmText = stringResource(R.string.ar_layout_delete),
      dismissText = stringResource(R.string.ar_layout_cancel),
      onConfirm = onConfirm,
      onDismiss = onDismiss,
      confirmModifier = Modifier.testTag(ArAreaTestTags.DELETE_CONFIRM),
      dismissModifier = Modifier.testTag(ArAreaTestTags.DELETE_DISMISS),
  )
}

/** Two areas of a festival, for the previews. */
private val PREVIEW_AREAS =
    listOf(SiteArea("hall", "e", "Main hall"), SiteArea("yard", "e", "Courtyard"))

/** Actions that do nothing, for the previews. */
internal val PREVIEW_AREA_ACTIONS = ArAreaActions({}, {}, { _, _ -> }, {}, {})

/** The hall shown to a user who may edit the layout. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A)
@Composable
internal fun ArAreaPickerPreview() {
  AppTheme {
    ArAreaPicker(
        ArUiState(areas = PREVIEW_AREAS, selectedAreaId = "hall", canEditLayout = true),
        PREVIEW_AREA_ACTIONS,
        Modifier.padding(12.dp),
    )
  }
}

/** The area shown was deleted on another phone: back in the default area. */
@Preview(showBackground = true, backgroundColor = 0xFF3A3A3A)
@Composable
internal fun ArAreaRemovedPreview() {
  AppTheme {
    ArAreaPicker(
        ArUiState(areas = PREVIEW_AREAS, areaRemoved = true),
        PREVIEW_AREA_ACTIONS,
        Modifier.padding(12.dp),
    )
  }
}

/** The name of a new area. */
@Preview(showBackground = true)
@Composable
internal fun ArAreaNameDialogPreview() {
  AppTheme {
    ArAreaNameDialog(
        title = stringResource(R.string.ar_area_new),
        confirmText = stringResource(R.string.ar_area_create),
        initial = "Courtyard",
        errorOf = { null },
        onConfirm = {},
        onDismiss = {},
    )
  }
}

/** The deletion of the hall, which has three objects. */
@Preview(showBackground = true)
@Composable
internal fun ArAreaDeleteDialogPreview() {
  AppTheme {
    ArAreaDeleteDialog(PREVIEW_AREAS.first(), objectCount = 3, onConfirm = {}, onDismiss = {})
  }
}
