package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.theseuntaylor.bookawards.data.ShowSection

@Composable
internal fun ShowSectionHeader(section: ShowSection) {
    Text(
        text = section.label,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            // Same as YearHeader: a pinned header mustn't let taps through to the row under it.
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}
