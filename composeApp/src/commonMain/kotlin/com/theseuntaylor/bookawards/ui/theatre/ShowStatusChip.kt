package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.theseuntaylor.bookawards.data.ShowStatus
import com.theseuntaylor.bookawards.ui.common.LabelChip

@Composable
internal fun ShowStatusChip(status: ShowStatus) {
    LabelChip(
        text = status.label,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )
}
