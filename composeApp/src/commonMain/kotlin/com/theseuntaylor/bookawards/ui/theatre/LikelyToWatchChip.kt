package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.theseuntaylor.bookawards.ui.common.LabelChip

const val LIKELY_TO_WATCH = "Likely to watch"

/** Marks a curated pick; tertiary so it reads apart from your own status chip beside it. */
@Composable
internal fun LikelyToWatchChip() {
    LabelChip(
        text = LIKELY_TO_WATCH,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
    )
}
