package com.theseuntaylor.plaudit.ui.list

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.theseuntaylor.plaudit.data.ReadingStatus
import com.theseuntaylor.plaudit.ui.common.LabelChip

@Composable
internal fun ReadingStatusChip(status: ReadingStatus) {
    LabelChip(
        text = status.label,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )
}
