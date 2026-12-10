// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.storage

import com.google.firebase.storage.FirebaseStorage
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test

class StorageRetriesTest {
  /** Breaks if an upload or a deletion is retried for longer than 30 seconds before it fails. */
  @Test
  fun init_limitsTheRetriesTo30Seconds() {
    val storage = mockk<FirebaseStorage>(relaxed = true)

    StorageRetries.init(storage)

    verify { storage.maxUploadRetryTimeMillis = 30_000L }
    verify { storage.maxOperationRetryTimeMillis = 30_000L }
  }
}
