// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map.placedobject

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/** Provides the placed objects repository used by the application. */
object PlacedObjectsRepositoryProvider {
  private val firebaseRepository: PlacedObjectsRepository by lazy {
    PlacedObjectsRepositoryFirebase(Firebase.firestore)
  }

  @Volatile private var override: PlacedObjectsRepository? = null

  /**
   * The repository in use: the Firestore one unless another was set. Setting one never builds the
   * Firestore repository.
   */
  var repository: PlacedObjectsRepository
    get() = override ?: firebaseRepository
    set(value) {
      override = value
    }

  /** Goes back to the Firestore-backed repository. Tests call it to undo an assignment. */
  fun reset() {
    override = null
  }
}
