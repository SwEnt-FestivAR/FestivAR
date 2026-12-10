// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
package com.android.festivar.ui.ar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.android.festivar.model.ar.ArPlacement
import com.android.festivar.model.ar.HeadingSource
import com.android.festivar.model.ar.ObjectSize
import com.android.festivar.model.ar.defaultSize
import com.android.festivar.model.ar.toArPlacement
import com.android.festivar.model.ar.toPlanPosition
import com.android.festivar.model.datarepository.DataRepository
import com.android.festivar.model.event.Event
import com.android.festivar.model.event.role.Permission
import com.android.festivar.model.map.geometry.GeoPosition
import com.android.festivar.model.map.geometry.LocalPosition
import com.android.festivar.model.map.geometry.normalizeDegrees
import com.android.festivar.model.map.placedobject.PlacedObject
import com.android.festivar.model.map.placedobject.PlacedObjectKind
import com.android.festivar.model.map.placedobject.PlacedObjectsRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The origin of the plan of the site, which is where the event is pinned on the map. An anchor
 * stands there unless the user chose an object to stand at.
 */
private val PLAN_ORIGIN = LocalPosition(0.0, 0.0)

/** How far the user is in placing the anchor. */
enum class ArPhase {
  /** The camera is looking for the ground. */
  SCANNING,

  /** The ground is found and can be tapped. */
  PLANE_FOUND,

  /** The anchor is on the ground, and the objects of the event are drawn around it. */
  ANCHOR_PLACED,
}

/** What a tap on the ground does now. */
enum class GroundTap {
  /** It places the anchor, or moves it: there is none yet, or the user asked to realign. */
  PLACE_ANCHOR,

  /** It stores a new object where the tap meets the ground. */
  ADD_OBJECT,

  /** Nothing: a stray tap must not move the whole layout. */
  NONE,
}

/** What the last add or delete did, for the screen to say once. */
enum class ArChange {
  /** An object was stored. */
  ADDED,

  /** An object was deleted. */
  DELETED,
}

/** Why the AR session lost track of where the phone is, as far as it can tell. */
enum class ArTrackingProblem {
  /** The phone moves too fast for the camera to follow. */
  MOVING_TOO_FAST,

  /** The place is too dark. */
  TOO_DARK,

  /** What the camera sees has too little detail, as a plain wall or floor. */
  TOO_FEW_DETAILS,

  /** Another app has the camera. */
  CAMERA_BUSY,

  /** The session gave no reason it can name. */
  OTHER,
}

/**
 * What the camera needs to draw one object around the anchor, and nothing more.
 *
 * @property objectId The identifier of the object, which keys its node in the scene.
 * @property name The name shown for the object.
 * @property placement Where the object sits around the anchor, and how it is turned.
 * @property size The size of the object.
 * @property selected Whether the object is the one the user selected.
 */
data class ArObjectPlacement(
    val objectId: String,
    val name: String,
    val placement: ArPlacement,
    val size: ObjectSize,
    val selected: Boolean,
)

/**
 * What the AR screen shows over the camera, and what the camera draws.
 *
 * @property phase how far the user is in placing the anchor.
 * @property failed the AR session could not start or stopped. A message covers the camera until the
 *   user tries again.
 * @property objects the objects of the event, kept up to date while the screen is shown.
 * @property objectsLoaded the objects were read at least once, or the read failed: until then an
 *   empty [objects] means "not known yet", not "none".
 * @property objectsUnavailable the objects could not be read: [objects] is then empty.
 * @property kindFilter the kinds shown, every kind when it is empty. It only holds kinds that
 *   [objects] has, so that a kind whose last object left cannot hide everything else.
 * @property selectedObjectId the object the user selected, always one of [visibleObjects].
 * @property compassHeadingDegrees the latest heading of the camera given by the compass, `null`
 *   while the compass has given none.
 * @property anchorHeadingDegrees the direction the anchor faces from true north when the
 *   declination is known, or the magnetic heading until then; `null` without a compass reading.
 * @property headingOffsetDegrees the turn the user added by hand to the layout, clockwise.
 * @property canEditLayout whether the user may add and delete objects. Editing the layout counts as
 *   editing the event.
 * @property addingKind the kind of the object the next tap on the ground adds, `null` when the user
 *   is not adding one.
 * @property writeFailed the last add or delete was refused or failed, and stored nothing. It clears
 *   when the user starts another add or delete.
 * @property lastChange what the last add or delete did, until the screen said it
 *   ([ArViewModel.onChangeShown]) or another one starts. `null` when there is nothing to say.
 * @property realigning the user asked to place the anchor again: the next tap on the ground moves
 *   it.
 * @property trackingProblem why the session lost track of the phone, `null` while it tracks. The
 *   objects are then drawn in the wrong place or not at all, until it tracks again.
 * @property compassUnreliable the compass said it cannot be trusted and has not said otherwise
 *   since: an anchor placed now would face a wrong heading.
 * @property anchorReferenceId the object the user says they stand at for the next anchor, always
 *   one of [objects]. `null` is the origin of the site, where the event is pinned on the map: it is
 *   the only choice on a site without objects.
 * @property anchorPlanPosition where the placed anchor stands on the plan. It is taken from the
 *   reference when the anchor is placed and kept, so that a reference moved or deleted afterwards
 *   does not shift the whole layout under the user.
 * @property declinationDegrees the correction already applied to the anchor heading, or to use for
 *   the next anchor if there is none yet.
 * @property isGone the event was found to exist no more, deleted while the screen was open or
 *   before: nothing can be changed in it, and a message with the way out covers the camera.
 */
data class ArUiState(
    val phase: ArPhase = ArPhase.SCANNING,
    val failed: Boolean = false,
    val objects: List<PlacedObject> = emptyList(),
    val objectsLoaded: Boolean = false,
    val objectsUnavailable: Boolean = false,
    val kindFilter: Set<PlacedObjectKind> = emptySet(),
    val selectedObjectId: String? = null,
    val compassHeadingDegrees: Double? = null,
    val anchorHeadingDegrees: Double? = null,
    val headingOffsetDegrees: Double = 0.0,
    val canEditLayout: Boolean = false,
    val addingKind: PlacedObjectKind? = null,
    val writeFailed: Boolean = false,
    val lastChange: ArChange? = null,
    val realigning: Boolean = false,
    val trackingProblem: ArTrackingProblem? = null,
    val compassUnreliable: Boolean = false,
    val anchorReferenceId: String? = null,
    val anchorPlanPosition: LocalPosition = PLAN_ORIGIN,
    internal val declinationDegrees: Double = 0.0,
    val isGone: Boolean = false,
) {
  /**
   * Whether the hint of the [phase] is shown: not over the message of a failure, nor over the one
   * of an event that is gone.
   */
  val showsHint: Boolean
    get() = !failed && !isGone

  /** Whether the anchor is on the ground. */
  val anchorPlaced: Boolean
    get() = phase == ArPhase.ANCHOR_PLACED

  /** The [objects] of the kinds in [kindFilter]. */
  val visibleObjects: List<PlacedObject>
    get() = if (kindFilter.isEmpty()) objects else objects.filter { it.kind in kindFilter }

  /** The object the next anchor is placed at, `null` when it is the origin of the site. */
  val anchorReference: PlacedObject?
    get() = objects.firstOrNull { it.objectId == anchorReferenceId }

  /**
   * Whether the user can choose what they stand at: before the anchor is placed, and while it is
   * placed again. Once it is placed the choice is made, and changing it would move nothing.
   */
  val canChooseAnchorReference: Boolean
    get() = realigning || !anchorPlaced

  /** The object the user selected, `null` when there is none. */
  val selectedObject: PlacedObject?
    get() = objects.firstOrNull { it.objectId == selectedObjectId }

  /**
   * Whether the heading of the layout is unknown, so that the user turns it by hand: the anchor was
   * placed without a compass, or no anchor is placed and the compass gave nothing yet.
   */
  val headingUnknown: Boolean
    get() = if (anchorPlaced) anchorHeadingDegrees == null else compassHeadingDegrees == null

  /** The heading the layout is drawn with: that of the anchor, 0 when unknown, plus the offset. */
  val effectiveHeadingDegrees: Double
    get() = normalizeDegrees((anchorHeadingDegrees ?: 0.0) + headingOffsetDegrees)

  /** The [visibleObjects] around the anchor, none before the anchor is placed. */
  val placements: List<ArObjectPlacement>
    get() =
        if (!anchorPlaced) emptyList()
        else
            visibleObjects.map {
              ArObjectPlacement(
                  objectId = it.objectId,
                  name = it.name,
                  placement =
                      toArPlacement(
                          it.position,
                          it.rotationDegrees,
                          anchorPlanPosition,
                          effectiveHeadingDegrees,
                      ),
                  size = ObjectSize(it.widthMeters, it.depthMeters, it.heightMeters),
                  selected = it.objectId == selectedObjectId,
              )
            }

  /** What a tap on the ground does now. */
  val groundTap: GroundTap
    get() =
        when {
          realigning || !anchorPlaced -> GroundTap.PLACE_ANCHOR
          addingKind != null -> GroundTap.ADD_OBJECT
          else -> GroundTap.NONE
        }

  /** This state without what lives and dies with an AR session. */
  internal fun withoutSession(failed: Boolean = false) =
      copy(
          phase = ArPhase.SCANNING,
          failed = failed,
          anchorHeadingDegrees = null,
          addingKind = null,
          realigning = false,
          trackingProblem = null,
      )

  /**
   * This state with [newObjects], read or failed to be read. The filter loses the kinds that no
   * object has any more: their chips are gone, so nothing could take them out of the filter, and
   * the last of them would leave the screen empty. A reference that is gone gives way to the origin
   * of the site, which the hint of the screen then names: the next anchor is never placed at an
   * object that no longer has a position.
   */
  internal fun withObjects(newObjects: List<PlacedObject>, unavailable: Boolean): ArUiState {
    val kinds = newObjects.map { it.kind }.toSet()
    return copy(
            objects = newObjects,
            objectsLoaded = true,
            objectsUnavailable = unavailable,
            kindFilter = kindFilter intersect kinds,
            anchorReferenceId =
                anchorReferenceId?.takeIf { id -> newObjects.any { it.objectId == id } },
        )
        .withValidSelection()
  }

  /** This state with the selection cleared when its object is gone or filtered out. */
  internal fun withValidSelection() =
      copy(
          selectedObjectId =
              selectedObjectId?.takeIf { id -> visibleObjects.any { it.objectId == id } }
      )
}

/**
 * Holds the state of the AR screen: the steps of the anchor, the objects of the event drawn around
 * it, and what the user may change in them. The screen tells it what the AR session saw; it does
 * not import ARCore, so it runs in a plain unit test.
 *
 * While something collects [uiState], which is while the screen is shown, it reads the role of the
 * user in the event, follows the objects of the event and the compass.
 *
 * @param eventId the event whose objects are shown.
 * @param userId the signed-in user, whose role in the event decides [ArUiState.canEditLayout].
 * @param dataRepository the app's data: the event from its [DataRepository.eventsRepository], the
 *   objects from its [DataRepository.placedObjectsRepository].
 * @param headingSource the compass, which gives magnetic headings.
 * @param declinationDegrees the magnetic declination at a place, positive east, which turns a
 *   magnetic heading into one from true north, the north the plan of the site is drawn from. It is
 *   asked for the place of the stored event; an event without a place, or one that could not be
 *   read, gets none.
 */
class ArViewModel(
    private val eventId: String,
    private val userId: String,
    private val dataRepository: DataRepository,
    private val headingSource: HeadingSource,
    private val declinationDegrees: (GeoPosition) -> Double = { 0.0 },
) : ViewModel() {
  private val _uiState = MutableStateFlow(ArUiState())

  /** The one state of the screen. */
  val uiState: StateFlow<ArUiState> = _uiState.asStateFlow()

  /** The name the object being added gets. */
  private var addingName = ""

  /** The add or delete under way, so that a second tap does not write twice. */
  private var write: Job? = null

  init {
    viewModelScope.launch {
      _uiState.subscriptionCount
          .map { it > 0 }
          .distinctUntilChanged()
          .collectLatest { watched -> if (watched) follow() }
    }
  }

  /**
   * A new AR session started: nothing is found or placed in it yet, and whatever failed before is
   * over. This ViewModel can outlive a session, across a rotation for instance.
   */
  fun onSessionStarted() = _uiState.update { it.withoutSession() }

  /**
   * The session saw the ground. It does not take an anchor already placed away, and it is ignored
   * after a failure: a last frame of the session that failed can still arrive.
   */
  fun onPlaneFound() = _uiState.update {
    if (!it.failed && it.phase == ArPhase.SCANNING) it.copy(phase = ArPhase.PLANE_FOUND) else it
  }

  /**
   * The user tapped the ground and the anchor is there now, for the first time or moved, which ends
   * a realignment. Ignored after a failure, as [onPlaneFound] is: a failed session has no anchor.
   *
   * The turn added by hand is kept only from one anchor with a compass heading to the next: it then
   * corrects the compass, which is as wrong as before. In every other case it was a turn from an
   * anchor that faced an unknown direction, and it would turn the new one at random.
   *
   * The anchor stands where the reference chosen by the user is on the plan at this moment, at the
   * origin of the site when they chose none.
   *
   * @param anchorHeadingDegrees the magnetic compass heading the anchor faces, `null` without a
   *   compass. It is kept turned by the declination at the place of the event, from true north.
   */
  fun onAnchorPlaced(anchorHeadingDegrees: Double?) = _uiState.update {
    if (it.failed) it
    else
        it.copy(
            phase = ArPhase.ANCHOR_PLACED,
            anchorHeadingDegrees =
                anchorHeadingDegrees?.let { heading ->
                  normalizeDegrees(heading + it.declinationDegrees)
                },
            anchorPlanPosition = it.anchorReference?.position ?: PLAN_ORIGIN,
            headingOffsetDegrees =
                if (it.anchorHeadingDegrees != null && anchorHeadingDegrees != null) {
                  it.headingOffsetDegrees
                } else {
                  0.0
                },
            realigning = false,
        )
  }

  /**
   * The session could not start or stopped. Its anchor and the ground it knew are gone with it, so
   * the scanning starts over once a session runs again.
   */
  fun onSessionFailed() = _uiState.update { it.withoutSession(failed = true) }

  /**
   * The session runs again. SceneView tries by itself when the app comes back, for instance once
   * the app that had the camera let it go, and it does so on the same session: no new one starts,
   * so this is where the failure ends.
   */
  fun onSessionResumed() = _uiState.update { if (it.failed) it.withoutSession() else it }

  /**
   * The session lost track of the phone because of [problem], or tracks again with `null`. Ignored
   * after a failure, whose message already has the screen.
   */
  fun onTrackingChanged(problem: ArTrackingProblem?) = _uiState.update {
    if (it.failed) it else it.copy(trackingProblem = problem)
  }

  /** The user asked to try again after a failure: the message leaves while AR starts over. */
  fun onRetry() = _uiState.update { it.withoutSession() }

  /** Shows or hides the objects of [kind]. With no kind chosen, every kind is shown. */
  fun onKindToggled(kind: PlacedObjectKind) = _uiState.update {
    val filter = if (kind in it.kindFilter) it.kindFilter - kind else it.kindFilter + kind
    it.copy(kindFilter = filter).withValidSelection()
  }

  /** The user tapped the object [objectId]: it is selected, or no longer if it already was. */
  fun onObjectTapped(objectId: String) = _uiState.update {
    it.copy(selectedObjectId = if (it.selectedObjectId == objectId) null else objectId)
        .withValidSelection()
  }

  /** The user turned the layout by hand by [deltaDegrees], clockwise. */
  fun onHeadingNudged(deltaDegrees: Double) = _uiState.update {
    it.copy(headingOffsetDegrees = normalizeDegrees(it.headingOffsetDegrees + deltaDegrees))
  }

  /**
   * The user says what they stand at for the next anchor: the object [objectId], or the origin of
   * the site with `null`. Ignored for an object the event does not have, and once the anchor is
   * placed, unless it is being placed again.
   */
  fun onAnchorReferenceChosen(objectId: String?) = _uiState.update { state ->
    val known = objectId == null || state.objects.any { it.objectId == objectId }
    if (state.canChooseAnchorReference && known) state.copy(anchorReferenceId = objectId) else state
  }

  /** The user asked to place the anchor again: the next tap on the ground moves it. */
  fun onRealignRequested() = _uiState.update { it.copy(realigning = true, addingKind = null) }

  /**
   * The user no longer wants to place the anchor again: the anchor stays where it is. Without an
   * anchor nothing changes, since the first tap on the ground must still place one.
   */
  fun onRealignCancelled() = _uiState.update {
    if (it.anchorPlaced) it.copy(realigning = false) else it
  }

  /**
   * The user asked to add an object of [kind] named [name]: the next tap on the ground stores it
   * there. Only a user who may edit the layout can, once the anchor is placed.
   */
  fun onAddRequested(kind: PlacedObjectKind, name: String) {
    if (!_uiState.value.canEditLayout || !_uiState.value.anchorPlaced) return
    addingName = name
    _uiState.update {
      it.copy(addingKind = kind, realigning = false, writeFailed = false, lastChange = null)
    }
  }

  /** The user no longer adds an object. */
  fun onAddCancelled() = _uiState.update { it.copy(addingKind = null) }

  /**
   * The user tapped the ground [x] metres right of the anchor and [z] metres behind it. While an
   * object is being added, it is stored there, turned the way the anchor faces, with the default
   * size of its kind, and the adding ends. Otherwise the tap does nothing here.
   *
   * The place on the plan is counted from where the anchor stands on it
   * ([ArUiState.anchorPlanPosition]), so an object added from an anchor placed at the stage is
   * stored next to the stage, for the map and for every other phone.
   */
  fun onGroundTapped(x: Double, z: Double) {
    val state = _uiState.value
    val kind = state.addingKind ?: return
    val heading = state.effectiveHeadingDegrees
    val anchorPosition = state.anchorPlanPosition
    val name = addingName
    write(ArChange.ADDED) { repository ->
      val size = kind.defaultSize()
      repository.addObject(
          PlacedObject(
              objectId = repository.getNewId(),
              eventId = eventId,
              name = name,
              kind = kind,
              position = toPlanPosition(x, z, anchorPosition, heading),
              widthMeters = size.widthMeters,
              depthMeters = size.depthMeters,
              heightMeters = size.heightMeters,
              rotationDegrees = heading,
          )
      )
      _uiState.update { it.copy(addingKind = null) }
    }
  }

  /** Deletes the selected object, for a user who may edit the layout. */
  fun onDeleteSelected() {
    val state = _uiState.value
    val objectId = state.selectedObjectId ?: return
    if (!state.canEditLayout) return
    write(ArChange.DELETED) { repository ->
      repository.deleteObject(eventId, objectId)
      _uiState.update { it.copy(selectedObjectId = null) }
    }
  }

  /** The screen said what the last add or delete did: it is not said twice. */
  fun onChangeShown() = _uiState.update { it.copy(lastChange = null) }

  /**
   * Runs [change] on the objects once the role of the user, read again from the stored event, still
   * lets them edit the layout: they may have been demoted since the screen opened. A change that
   * went through sets [ArUiState.lastChange] to [done]. A refused or failed one sets
   * [ArUiState.writeFailed]; a refusal also ends the adding. An event that exists no more writes
   * nothing and sets [ArUiState.isGone] instead.
   */
  private fun write(done: ArChange, change: suspend (PlacedObjectsRepository) -> Unit) {
    if (write?.isActive == true) return
    _uiState.update { it.copy(writeFailed = false, lastChange = null) }
    write = viewModelScope.launch {
      try {
        val repository = checkNotNull(dataRepository.placedObjectsRepository)
        // Read apart from the change: an object deleted meanwhile throws the same exception, and
        // it is a failed write, not an event that is gone.
        val event =
            try {
              dataRepository.eventsRepository.getEvent(eventId)
            } catch (_: NoSuchElementException) {
              markGone()
              return@launch
            }
        val allowed = mayEditLayout(event)
        _uiState.update { it.copy(canEditLayout = allowed) }
        if (allowed) {
          change(repository)
          _uiState.update { it.copy(lastChange = done) }
        } else {
          _uiState.update { it.copy(writeFailed = true, addingKind = null) }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update { it.copy(writeFailed = true) }
      }
    }
  }

  /**
   * Reads the role of the user and the place of the event, then follows the objects and the
   * compass, until cancelled.
   */
  private suspend fun follow() = coroutineScope {
    launch { loadEvent() }
    launch { followObjects() }
    launch {
      headingSource.reliable.collect { reliable ->
        _uiState.update { it.copy(compassUnreliable = !reliable) }
      }
    }
    headingSource.headings.collect { heading ->
      _uiState.update { it.copy(compassHeadingDegrees = heading) }
    }
  }

  /**
   * Reads whether the user may edit the layout, and the declination at the place of the event. A
   * failed read keeps what was known; an event that exists no more sets [ArUiState.isGone].
   */
  private suspend fun loadEvent() {
    try {
      val event = dataRepository.eventsRepository.getEvent(eventId)
      val canEditLayout = mayEditLayout(event)
      val newDeclination = event.location?.let { declinationDegrees(it.position) } ?: 0.0
      _uiState.update { state ->
        val correction = newDeclination - state.declinationDegrees
        state.copy(
            canEditLayout = canEditLayout,
            anchorHeadingDegrees =
                state.anchorHeadingDegrees?.let { heading ->
                  normalizeDegrees(heading + correction)
                },
            declinationDegrees = newDeclination,
        )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: NoSuchElementException) {
      markGone()
    } catch (e: Exception) {
      return
    }
  }

  /**
   * Follows the objects of the event. A missing or failing repository gives none, flagged. Each
   * change after the first read reads the event again: a deleted event loses its objects one by
   * one, and a role may have changed with them.
   */
  private suspend fun followObjects() {
    try {
      var first = true
      checkNotNull(dataRepository.placedObjectsRepository).observeObjects(eventId).collect { objects
        ->
        _uiState.update { it.withObjects(objects, unavailable = false) }
        if (!first) loadEvent()
        first = false
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      _uiState.update { it.withObjects(emptyList(), unavailable = true) }
    }
  }

  /**
   * Whether the user, as a member of [event], holds [Permission.CAN_EDIT_EVENT]: there is no
   * permission of its own for the layout, so editing it counts as editing the event. A user who is
   * no longer a member may not.
   */
  private fun mayEditLayout(event: Event) =
      userId in event.roles && event.canAct(userId, Permission.CAN_EDIT_EVENT)

  // The repositories throw NoSuchElementException for an event that is not stored. Nothing is
  // left to add to or to delete from, and the news of a change made before no longer matters.
  private fun markGone() = _uiState.update {
    it.copy(
        isGone = true,
        canEditLayout = false,
        addingKind = null,
        writeFailed = false,
        lastChange = null,
    )
  }
}
