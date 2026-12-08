// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.firestore

/**
 * Thrown when the app is offline and the asked data was never loaded, so it is not in the cache: a
 * screen shows a clear message instead of an endless loading.
 */
class NotCachedException(message: String) : Exception(message)
