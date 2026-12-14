package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.theseuntaylor.bookawards.data.Show
import com.theseuntaylor.bookawards.data.ShowStatus
import com.theseuntaylor.bookawards.data.dateLabel
import kotlinx.datetime.LocalDate

@Composable
internal fun ShowListItem(show: Show, status: ShowStatus?, today: LocalDate, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { ShowThumbnail(show) },
        overlineContent = { Text(show.venue) },
        headlineContent = { Text(show.title) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (show.note ?: show.credits)?.let { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        show.dateLabel(today),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (show.likelyToWatch) LikelyToWatchChip()
                    status?.let { ShowStatusChip(it) }
                }
            }
        }
    )
}

/** The venue's artwork, cropped square; a blank tile keeps rows aligned when a show has none. */
@Composable
private fun ShowThumbnail(show: Show) {
    Box(
        Modifier
            .size(64.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        show.imageUrl?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = "Artwork for ${show.title}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
