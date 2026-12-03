package com.theseuntaylor.bookawards.ui.theatre

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.theseuntaylor.bookawards.data.ShowStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShowStatusRow(status: ShowStatus?, onChange: (ShowStatus?) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp)) {
        ShowStatus.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = status == option,
                // Like the reading status: tapping the selected one again clears it.
                onClick = { onChange(if (status == option) null else option) },
                shape = SegmentedButtonDefaults.itemShape(index, ShowStatus.entries.size)
            ) {
                Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
