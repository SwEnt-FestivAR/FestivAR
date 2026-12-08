// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TAG = "PendingChangesStore"

/**
 * Keeps the changes made offline until they are sent, in the order they were made.
 *
 * With a [file], the changes are also written to it, so that they survive a restart: they are read
 * back from it when the store is created. Without one, they are kept in memory only, for the tests.
 *
 * @param file where the changes are kept on the phone, or null to keep them in memory only.
 * @param ioDispatcher where the file is written.
 */
class PendingChangesStore(
    private val file: File? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val mutex = Mutex()

  private val _changes = MutableStateFlow(file?.let(::readChanges).orEmpty())

  /** The changes still waiting, in the order they were made. */
  val changes: StateFlow<List<PendingChange>> = _changes.asStateFlow()

  /** Whether a change of the document [documentId] of [collection] is still waiting. */
  fun isWaiting(collection: String, documentId: String): Boolean =
      _changes.value.any { it.isOf(collection, documentId) }

  /**
   * Keeps [change]. A document has at most one change waiting: a later change of it replaces the
   * data of the one waiting, which keeps its place, its kind and its base data. So a document
   * created offline is still sent as a create, and an edit is still compared with the document as
   * the phone had it first.
   */
  suspend fun add(change: PendingChange) = mutex.withLock {
    val current = _changes.value
    val waiting = current.firstOrNull { it.isOf(change.collection, change.documentId) }
    save(
        if (waiting == null) current + change
        else current.map { if (it === waiting) waiting.copy(data = change.data) else it }
    )
  }

  /**
   * Forgets [change], once it is refused. If a later change was merged into it in the meantime, it
   * stays, so that this later change is not lost: it is sent the next time.
   */
  suspend fun remove(change: PendingChange) = mutex.withLock {
    save(_changes.value.filterNot { it == change })
  }

  /**
   * Forgets [change], once it is written. If a later change was merged into it in the meantime, it
   * stays, and is now an edit of the data just written: so it is not taken for an edit of someone
   * else, and a document created offline is not created again.
   */
  suspend fun markApplied(change: PendingChange) = mutex.withLock {
    save(
        _changes.value.mapNotNull {
          when {
            it == change -> null
            it.id == change.id -> it.copy(kind = PendingChangeKind.EDIT, baseData = change.data)
            else -> it
          }
        }
    )
  }

  /**
   * Keeps [changes], in the file too if there is one. They are turned into JSON first, also without
   * a file, so that a value that cannot be kept is refused the same way in the tests.
   */
  private suspend fun save(changes: List<PendingChange>) {
    val json = JSONArray(changes.map(::changeToJson)).toString()
    if (file != null) withContext(ioDispatcher) { writeChanges(file, json) }
    _changes.value = changes
  }
}

private fun PendingChange.isOf(collection: String, documentId: String) =
    this.collection == collection && this.documentId == documentId

/**
 * The changes kept in [file], or none if it does not exist yet. A file that cannot be read is
 * logged and its changes are left out, so that the app still starts.
 */
private fun readChanges(file: File): List<PendingChange> {
  if (!file.exists()) return emptyList()
  return try {
    val array = JSONArray(file.readText())
    (0 until array.length()).map { changeFromJson(array.getJSONObject(it)) }
  } catch (e: IOException) {
    Log.e(TAG, "The pending changes could not be read", e)
    emptyList()
  } catch (e: JSONException) {
    Log.e(TAG, "The pending changes could not be read", e)
    emptyList()
  } catch (e: IllegalArgumentException) {
    // An unknown kind.
    Log.e(TAG, "The pending changes could not be read", e)
    emptyList()
  } catch (e: ClassCastException) {
    // Data that is not an object.
    Log.e(TAG, "The pending changes could not be read", e)
    emptyList()
  }
}

/**
 * Writes [json] to [file] in one go: it is written to a file next to it, which then replaces it, so
 * that a write that stops halfway leaves the previous content.
 */
private fun writeChanges(file: File, json: String) {
  val next = File(file.parentFile, "${file.name}.next")
  next.writeText(json)
  Files.move(
      next.toPath(),
      file.toPath(),
      StandardCopyOption.REPLACE_EXISTING,
      StandardCopyOption.ATOMIC_MOVE,
  )
}

private fun changeToJson(change: PendingChange): JSONObject =
    JSONObject()
        .put("id", change.id)
        .put("collection", change.collection)
        .put("documentId", change.documentId)
        .put("kind", change.kind.name)
        .put("data", toJson(change.data))
        .put("baseData", toJson(change.baseData))

@Suppress("UNCHECKED_CAST")
private fun changeFromJson(json: JSONObject): PendingChange =
    PendingChange(
        id = json.getString("id"),
        collection = json.getString("collection"),
        documentId = json.getString("documentId"),
        kind = PendingChangeKind.valueOf(json.getString("kind")),
        data = fromJson(json.get("data")) as Map<String, Any?>,
        baseData = fromJson(json.get("baseData")) as Map<String, Any?>?,
    )

/** [value] as JSON. Only the values of [PendingChange.data] can be kept. */
private fun toJson(value: Any?): Any =
    when (value) {
      null -> JSONObject.NULL
      is String,
      is Boolean -> value
      is Int,
      is Long,
      is Short,
      is Byte -> (value as Number).toLong()
      is Float,
      is Double -> (value as Number).toDouble()
      is Map<*, *> ->
          JSONObject().apply {
            value.forEach { (key, item) ->
              require(key is String) { "A key of the data of a pending change is not a string." }
              put(key, toJson(item))
            }
          }
      is List<*> -> JSONArray().apply { value.forEach { put(toJson(it)) } }
      else ->
          throw IllegalArgumentException(
              "A ${value::class.java.simpleName} cannot be kept in a pending change."
          )
    }

/**
 * The value kept as [json]. JSON writes 2.0 as 2, so a number with no decimal part comes back as a
 * [Long].
 */
private fun fromJson(json: Any?): Any? =
    when (json) {
      null,
      JSONObject.NULL -> null
      is JSONObject -> json.keys().asSequence().associateWith { fromJson(json.get(it)) }
      is JSONArray -> (0 until json.length()).map { fromJson(json.get(it)) }
      is Int -> json.toLong()
      else -> json
    }
