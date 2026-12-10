// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.model.ar

import android.content.Context

/**
 * Provides the [ArSupport] that the way into AR asks. An emulator has no ARCore, so an end-to-end
 * test sets [override] to a fake answer and sets it back to `null` when done. [override] is mutable
 * for testing purposes only.
 */
object ArSupportProvider {
  // @Volatile: a test can set the support on one thread and the main thread read it.
  /** The support a test set, or `null` for the one of this phone. */
  @Volatile var override: ArSupport? = null

  /** The support that was set, else the one of this phone over ARCore, built from [context]. */
  fun of(context: Context): ArSupport = override ?: ArCoreSupport(context)
}
