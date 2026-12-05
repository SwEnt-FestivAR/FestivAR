// Co-authored-by: Claude Fable 5.2 <noreply@anthropic.com>
package com.android.festivar.ui.ar

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** How far the user is in placing the anchor. */
enum class ArPhase {
  /** The camera is looking for the ground. */
  SCANNING,

  /** The ground is found and can be tapped. */
  PLANE_FOUND,

  /** The anchor is on the ground. A tap moves it. */
  ANCHOR_PLACED,
}

/**
 * What the AR screen shows over the camera.
 *
 * @property phase how far the user is in placing the anchor.
 * @property failed the AR session could not start or stopped. A message covers the camera until the
 *   user tries again.
 */
data class ArUiState(val phase: ArPhase = ArPhase.SCANNING, val failed: Boolean = false) {
  /** Whether the hint of the [phase] is shown: not over the message of a failure. */
  val showsHint: Boolean
    get() = !failed
}

/**
 * Holds the state of the AR screen: scanning, plane found, anchor placed. The screen tells it what
 * the AR session saw; it does not import ARCore, so it runs in a plain unit test.
 */
class ArViewModel : ViewModel() {
  private val _uiState = MutableStateFlow(ArUiState())

  /** The one state of the screen. */
  val uiState: StateFlow<ArUiState> = _uiState.asStateFlow()

  /**
   * A new AR session started: nothing is found or placed in it yet, and whatever failed before is
   * over. This ViewModel can outlive a session, across a rotation for instance.
   */
  fun onSessionStarted() = _uiState.update { ArUiState() }

  /**
   * The session saw the ground. It does not take an anchor already placed away, and it is ignored
   * after a failure: a last frame of the session that failed can still arrive.
   */
  fun onPlaneFound() = _uiState.update {
    if (!it.failed && it.phase == ArPhase.SCANNING) it.copy(phase = ArPhase.PLANE_FOUND) else it
  }

  /**
   * The user tapped the ground and the anchor is there now, for the first time or moved. Ignored
   * after a failure, as [onPlaneFound] is: a failed session has no anchor.
   */
  fun onAnchorPlaced() = _uiState.update {
    if (it.failed) it else it.copy(phase = ArPhase.ANCHOR_PLACED)
  }

  /**
   * The session could not start or stopped. Its anchor and the ground it knew are gone with it, so
   * the scanning starts over once a session runs again.
   */
  fun onSessionFailed() = _uiState.update { ArUiState(failed = true) }

  /**
   * The session runs again. SceneView tries by itself when the app comes back, for instance once
   * the app that had the camera let it go, and it does so on the same session: no new one starts,
   * so this is where the failure ends.
   */
  fun onSessionResumed() = _uiState.update { if (it.failed) ArUiState() else it }

  /** The user asked to try again after a failure: the message leaves while AR starts over. */
  fun onRetry() = _uiState.update { ArUiState() }
}
