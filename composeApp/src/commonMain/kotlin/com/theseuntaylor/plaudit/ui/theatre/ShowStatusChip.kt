package com.theseuntaylor.plaudit.ui.theatre

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.theseuntaylor.plaudit.data.ShowStatus
import com.theseuntaylor.plaudit.ui.common.LabelChip

@Composable
internal fun ShowStatusChip(status: ShowStatus) {
    LabelChip(
        text = status.label,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )
}
