package com.theseuntaylor.bookawards.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theseuntaylor.bookawards.data.Award

/** The pinned heading for one award's books in a year, e.g. "2026 (Booker Prize)". */
@Composable
internal fun YearHeader(year: Int, award: Award) {
    Text(
        // The award 2sp smaller than the year.
        text = buildAnnotatedString {
            append(year.toString())
            withStyle(SpanStyle(fontSize = (MaterialTheme.typography.headlineSmall.fontSize.value - 2).sp)) {
                append(" (${award.displayName})")
            }
        },
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            // A pinned header is drawn over the row scrolling under it; without this, taps fall through to that row.
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}
