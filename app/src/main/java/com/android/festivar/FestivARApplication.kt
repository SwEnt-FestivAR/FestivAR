// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar

import android.app.Application
import com.android.festivar.model.firestore.FirestoreCache
import com.android.festivar.model.offline.PendingChangesStoreProvider
import com.android.festivar.model.storage.StorageRetries
import com.google.firebase.FirebaseApp

/**
 * The app process. It sets what must be set once, before any screen starts: unlike an activity, it
 * is not created again when the language or the theme changes.
 */
class FestivARApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    // Before any screen, so that every repository keeps its offline changes in the same file.
    PendingChangesStoreProvider.init(this)
    // Firebase is not started in the unit tests, which run without its configuration.
    if (FirebaseApp.getApps(this).isNotEmpty()) {
      FirestoreCache.init()
      // So that a file sent while the connection drops fails instead of sending for minutes.
      StorageRetries.init()
    }
  }
}
