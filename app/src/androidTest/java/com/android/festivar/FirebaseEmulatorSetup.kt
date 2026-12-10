// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import com.android.festivar.model.firestore.FirestoreCache
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.google.firebase.storage.storage
import kotlinx.coroutines.tasks.await

private const val EMULATOR_HOST = "10.0.2.2"
private const val FIRESTORE_PORT = 8080

object FirebaseEmulatorSetup {
  private var configured = false

  @Synchronized
  fun configure() {
    if (configured) return

    Firebase.auth.useEmulator(EMULATOR_HOST, 9099)
    Firebase.firestore.useEmulator(EMULATOR_HOST, FIRESTORE_PORT)
    Firebase.storage.useEmulator(EMULATOR_HOST, 9199)
    configured = true
  }

  /**
   * Stops Firestore and starts a new instance on the same disk cache, as when the app restarts. The
   * new instance gets the cache of the app and the emulator before its first use, so that the next
   * tests use it as they used the old one.
   */
  suspend fun restartFirestore() {
    Firebase.firestore.terminate().await()
    FirestoreCache.init()
    Firebase.firestore.useEmulator(EMULATOR_HOST, FIRESTORE_PORT)
  }
}

/**
 * Runs [block] with the network of Firestore off, as on a device offline, then turns it back on,
 * also when [block] fails, so that the next tests reach the emulator.
 */
suspend fun <T> whileOffline(block: suspend () -> T): T {
  Firebase.firestore.disableNetwork().await()
  try {
    return block()
  } finally {
    Firebase.firestore.enableNetwork().await()
  }
}
