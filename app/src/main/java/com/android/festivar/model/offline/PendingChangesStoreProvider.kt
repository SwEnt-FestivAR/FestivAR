// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.offline

import android.content.Context
import java.io.File

/**
 * Provides a single [PendingChangesStore] in the app, so that every repository keeps its offline
 * changes in the same place, and the sync sends them all. `store` is mutable for testing purposes.
 *
 * Like the connectivity, it cannot build its store by itself: the file is in the folder of the app,
 * which needs a [Context], so FestivARApplication builds it with [init]. Until then, it uses a
 * store kept in memory only.
 */
object PendingChangesStoreProvider {
  /** The file of the app folder where the changes made offline are kept. */
  const val FILE_NAME = "pending_changes.json"

  // @Volatile: the store can be set on one thread (for example a test) and read on another (the
  // main thread). It makes a write visible to every thread right away, so no thread keeps using a
  // stale store.
  @Volatile private var fileStore: PendingChangesStore? = null
  @Volatile private var override: PendingChangesStore? = null
  private val local = PendingChangesStore()

  /**
   * Builds the store kept in [FILE_NAME], and reads back the changes kept there.
   * FestivARApplication calls it before any screen; the next calls do nothing, so that two stores
   * never write the same file.
   */
  @Synchronized
  fun init(context: Context) {
    if (fileStore == null) {
      fileStore = PendingChangesStore(File(context.filesDir, FILE_NAME))
    }
  }

  /**
   * The store in use: the one that was set, else the one built by [init], else the one kept in
   * memory (for example in a test that does not care about offline changes).
   */
  var store: PendingChangesStore
    get() = override ?: fileStore ?: local
    set(value) {
      override = value
    }

  /**
   * Goes back to the store built by [init] (or the one in memory). Tests call it to undo an
   * assignment.
   */
  fun reset() {
    override = null
  }
}
