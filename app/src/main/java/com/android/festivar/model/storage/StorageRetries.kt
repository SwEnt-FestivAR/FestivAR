// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.storage

import com.google.firebase.Firebase
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage

/** The most an upload or a deletion of a file is retried before it fails: 30 seconds. */
const val STORAGE_RETRY_LIMIT_MS = 30_000L

/**
 * Makes a file sent while the connection drops fail after [STORAGE_RETRY_LIMIT_MS]. By default,
 * Firebase Storage retries an upload for 10 minutes and the other operations (the download URL, a
 * deletion) for 2 minutes, during which the screen stays on "Sending"; once the upload fails, the
 * screen shows its error and its Retry.
 */
object StorageRetries {
  /** Sets the retry limits of [storage]. It runs once, when the app process starts. */
  fun init(storage: FirebaseStorage = Firebase.storage) {
    storage.maxUploadRetryTimeMillis = STORAGE_RETRY_LIMIT_MS
    storage.maxOperationRetryTimeMillis = STORAGE_RETRY_LIMIT_MS
  }
}
