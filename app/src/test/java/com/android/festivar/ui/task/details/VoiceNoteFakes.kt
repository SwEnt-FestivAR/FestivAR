// Co-authored-by: Copilot App
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.task.details

import com.android.festivar.model.audio.Audio
import com.android.festivar.model.audio.AudioRepository
import com.android.festivar.model.audio.PlayerState
import com.android.festivar.model.audio.RecorderState
import com.android.festivar.model.audio.VoicePlayer
import com.android.festivar.model.audio.VoiceRecorder
import com.android.festivar.model.task.Task
import com.android.festivar.model.task.TasksRepository
import com.android.festivar.model.task.TasksRepositoryLocal
import java.io.File
import java.nio.file.Files
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A [VoiceRecorder] that records nothing: it hands out empty files and can be made to fail. */
class FakeVoiceRecorder : VoiceRecorder {
  private val directory = Files.createTempDirectory("fake-recorder").toFile()
  private val _state = MutableStateFlow<RecorderState>(RecorderState.Idle)
  override val state: StateFlow<RecorderState> = _state

  /** Thrown by [start] when not null. */
  var startFailure: Exception? = null

  /** Thrown by [stop] when not null. */
  var stopFailure: Exception? = null

  /** The duration of the next recordings. */
  var duration: Duration = Duration.ofSeconds(5)
  /** The waveform of the next recordings. */
  var waveform: List<Float> = emptyList()

  var starts = 0
  var cancels = 0
  var cancelCalls = 0

  /** The last audio handed out by [stop]. */
  var lastAudio: Audio? = null

  override fun start() {
    startFailure?.let { throw it }
    check(_state.value !is RecorderState.Recording) { "Already recording." }
    starts++
    _state.value = RecorderState.Recording(Duration.ZERO)
  }

  override fun pause() {
    val recording = _state.value as? RecorderState.Recording
    check(recording != null && !recording.isPaused) { "No running recording." }
    _state.value = recording.copy(isPaused = true)
  }

  override fun resume() {
    val recording = _state.value as? RecorderState.Recording
    check(recording != null && recording.isPaused) { "No paused recording." }
    _state.value = recording.copy(isPaused = false)
  }

  override fun stop(): Audio {
    check(_state.value is RecorderState.Recording) { "Not recording." }
    _state.value = RecorderState.Idle
    stopFailure?.let { throw it }
    return Audio(File.createTempFile("note", ".m4a", directory), duration, waveform).also {
      lastAudio = it
    }
  }

  override fun cancel() {
    cancelCalls++
    if (_state.value is RecorderState.Recording) cancels++
    _state.value = RecorderState.Idle
  }

  /** Simulates a recording that fails by itself, as when the microphone is taken. */
  fun fail() {
    _state.value = RecorderState.Failed
  }
}

/** A [AudioRepository] in memory: remembers the calls, can fail and can be made to wait. */
class FakeAudioRepository : AudioRepository {
  /** Thrown by [upload] when not null. */
  var uploadFailure: Exception? = null

  /** Thrown by [delete] when not null. */
  var deleteFailure: Exception? = null

  /** While not null, [upload] waits for it to complete. */
  var uploadGate: CompletableDeferred<Unit>? = null

  /** While not null, [delete] waits for it to complete. */
  var deleteGate: CompletableDeferred<Unit>? = null

  /** Called when [delete] starts removing an audio file. */
  var onDelete: ((String) -> Unit)? = null

  /** The task ids of the uploads, in order. */
  val uploads = mutableListOf<String>()

  /** The URLs of the deletions asked, in order. */
  val deletions = mutableListOf<String>()

  override fun getNewUid(): String = "uid"

  override suspend fun upload(audio: Audio, taskId: String, subFolder: String): String {
    uploadGate?.await()
    uploadFailure?.let { throw it }
    uploads += taskId
    val prefix = if (subFolder == "voice-note") "" else "$subFolder/"
    return "https://fake/$prefix$taskId/${uploads.size}.m4a"
  }

  override suspend fun delete(audioUrl: String) {
    deleteGate?.await()
    onDelete?.invoke(audioUrl)
    deletions += audioUrl
    deleteFailure?.let { throw it }
  }
}

/** A [VoicePlayer] that plays nothing but keeps the state a real one would have. */
class FakeVoicePlayer : VoicePlayer {
  private val _state = MutableStateFlow<PlayerState>(PlayerState.Idle)
  override val state: StateFlow<PlayerState> = _state

  private val _position = MutableStateFlow(Duration.ZERO)
  override val position: StateFlow<Duration> = _position

  /** The URLs asked to play, in order. */
  val played = mutableListOf<String>()

  var resumed = 0

  var released = false

  override fun play(audioUrl: String) {
    played += audioUrl
    _state.value = PlayerState.Playing(audioUrl)
    _position.value = Duration.ZERO
  }

  override fun pause() {
    val playing = _state.value as? PlayerState.Playing ?: return
    _state.value = PlayerState.Paused(playing.audioUrl)
  }

  override fun resume() {
    val paused = _state.value as? PlayerState.Paused ?: return
    resumed++
    _state.value = PlayerState.Playing(paused.audioUrl)
  }

  override fun stop() {
    _state.value = PlayerState.Idle
    _position.value = Duration.ZERO
  }

  override fun seekTo(position: Duration) {
    if (_state.value is PlayerState.Idle || _state.value is PlayerState.Failed) return
    _position.value = position
  }

  override fun release() {
    released = true
  }

  /** Simulates a note that cannot be played. */
  fun fail(audioUrl: String) {
    _state.value = PlayerState.Failed(audioUrl)
    _position.value = Duration.ZERO
  }
}

/** A [TasksRepository] whose [editTask] can be made to fail, to test a save that goes wrong. */
class EditFailingRepository(val local: TasksRepositoryLocal = TasksRepositoryLocal()) :
    TasksRepository by local {
  /** Thrown by [editTask] when not null. */
  var editFailure: Exception? = null

  override suspend fun editTask(taskId: String, newValue: Task) {
    editFailure?.let { throw it }
    local.editTask(taskId, newValue)
  }
}
