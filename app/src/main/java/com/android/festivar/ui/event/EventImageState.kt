package com.android.festivar.ui.event

// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

import androidx.annotation.StringRes

/**
 * What [EventImageHandler] reads and changes in the state of an event form.
 *
 * @param S The state implementing this interface, which every change returns.
 */
interface EventImageState<S : EventImageState<S>> {
  /** URL of the event image, or null when there is none. */
  val imageUrl: String?

  /** Whether the form has an image. */
  val hasImage: Boolean
    get() = !imageUrl.isNullOrEmpty()

  /** True while the form is busy saving, which also covers an image upload. */
  val isSaving: Boolean

  /** Resource id of the form error message, or null without one. */
  @get:StringRes val errorMsg: Int?

  /** True when the delete image confirmation dialog should be shown. */
  val showDeleteImageConfirmation: Boolean

  /**
   * True when a removed or replaced image must stay in storage for now, because the stored event
   * still points to it.
   */
  val defersImageDeletion: Boolean

  /** Returns this state with the given image fields, keeping every other field. */
  fun withImageFields(
      imageUrl: String? = this.imageUrl,
      isSaving: Boolean = this.isSaving,
      @StringRes errorMsg: Int? = this.errorMsg,
      showDeleteImageConfirmation: Boolean = this.showDeleteImageConfirmation,
  ): S
}
