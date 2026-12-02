// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.android.festivar.model.map

import okhttp3.OkHttpClient

/**
 * Provides a single instance of the [LocationRepository] in the app. Nominatim allows one request
 * per second and [NominatimLocationRepository] throttles per instance, so every screen must go
 * through this provider to share the same one. `repository` is mutable for testing purposes.
 */
object LocationRepositoryProvider {
  private val nominatimRepository: LocationRepository by lazy {
    NominatimLocationRepository(OkHttpClient())
  }

  // @Volatile: a test can set the repository on one thread and the main thread read it.
  @Volatile private var override: LocationRepository? = null

  /** The repository in use: the one that was set, else the shared Nominatim one. */
  var repository: LocationRepository
    get() = override ?: nominatimRepository
    set(value) {
      override = value
    }

  /** Goes back to the Nominatim repository. Tests call it to undo an assignment. */
  fun reset() {
    override = null
  }
}
