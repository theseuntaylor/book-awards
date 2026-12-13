package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * "Likely to watch" first (off: every show), then one chip per venue in the data, all on until you turn some off
 * (so a new venue shows up by itself).
 */
@Composable
internal fun VenueFilterRow(
    likelyToWatchOnly: Boolean,
    onToggleLikelyToWatch: () -> Unit,
    venues: List<String>,
    hiddenVenues: Set<String>,
    onToggle: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = likelyToWatchOnly,
            onClick = onToggleLikelyToWatch,
            label = { Text(LIKELY_TO_WATCH) },
            leadingIcon = if (likelyToWatchOnly) {
                { Icon(Icons.Filled.Done, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            } else {
                null
            }
        )
        venues.forEach { venue ->
            val selected = venue !in hiddenVenues
            FilterChip(
                selected = selected,
                onClick = { onToggle(venue) },
                label = { Text(venue) },
                leadingIcon = if (selected) {
                    { Icon(Icons.Filled.Done, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                }
            )
        }
    }
}
