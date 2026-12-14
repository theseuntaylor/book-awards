package com.theseuntaylor.bookawards.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.theseuntaylor.bookawards.data.Nomination
import com.theseuntaylor.bookawards.data.NominationStatus
import com.theseuntaylor.bookawards.data.ReadingStatus
import com.theseuntaylor.bookawards.ui.common.WinnerChip

@Composable
internal fun NominationListItem(
    nomination: Nomination,
    readingStatus: ReadingStatus?,
    onClick: () -> Unit
) {
    val isWinner = nomination.status == NominationStatus.WINNER
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { BookThumbnail(nomination) },
        overlineContent = { Text(nomination.award.displayName) },
        headlineContent = { Text(nomination.title) },
        supportingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Long author names shrink so the chip stays visible.
                Text(nomination.author, modifier = Modifier.weight(1f, fill = false))
                readingStatus?.let { ReadingStatusChip(it) }
            }
        },
        trailingContent = {
            if (isWinner) {
                WinnerChip()
            } else {
                Text(
                    text = nomination.status.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

/**
 * The cover, uncropped at the theatre thumbnail's height; a blank tile keeps rows aligned when a book has none.
 * Decorative: the row already reads the title, and the Library's E2E checks count "Cover of …" descriptions.
 */
@Composable
private fun BookThumbnail(nomination: Nomination) {
    Box(
        Modifier
            .size(width = 44.dp, height = 64.dp)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        nomination.coverThumbnailUrl?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
