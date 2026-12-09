// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.firestore

import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

/** The most Firestore keeps on the disk: 250 MB. Past it, the data read longest ago goes first. */
const val FIRESTORE_CACHE_SIZE_BYTES = 250L * 1024 * 1024

/**
 * Keeps the data read from Firestore on the disk, so that it can be read offline, also after the
 * app restarts.
 */
object FirestoreCache {
  /**
   * Sets the cache of [db]. Firestore refuses a change of its settings once it has been used, so it
   * must run before any read or write: it runs once, when the app process starts.
   */
  fun init(db: FirebaseFirestore = Firebase.firestore) {
    db.firestoreSettings = firestoreSettings {
      setLocalCacheSettings(persistentCacheSettings { setSizeBytes(FIRESTORE_CACHE_SIZE_BYTES) })
    }
  }
}
