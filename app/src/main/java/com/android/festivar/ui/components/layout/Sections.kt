// Written with the help of an AI coding assistant and reviewed line by line by the author.
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.android.festivar.ui.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The gap above a section label. */
private val SectionLabelTopPadding = 16.dp

/** The gap below a section label. */
private val SectionLabelBottomPadding = 8.dp

/** The thickness of a hairline. */
private val HairlineThickness = 1.dp

/** Small caps section label: "Now", "Morning". */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
  Text(
      text = text.uppercase(),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier =
          modifier
              .fillMaxWidth()
              .padding(top = SectionLabelTopPadding, bottom = SectionLabelBottomPadding),
  )
}

/** A 1dp rule in the hairline colour. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
  Box(
      modifier
          .fillMaxWidth()
          .height(HairlineThickness)
          .background(MaterialTheme.colorScheme.outlineVariant)
  )
}
