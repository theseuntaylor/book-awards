package com.theseuntaylor.bookawards.ui.book

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import com.theseuntaylor.bookawards.data.Nomination
import com.theseuntaylor.bookawards.data.shopLinks

@Composable
internal fun WhereToBuySection(nomination: Nomination) {
    val uriHandler = LocalUriHandler.current
    Column {
        SectionTitle("Where to buy")
        nomination.shopLinks.forEach { link ->
            ListItem(
                modifier = Modifier.clickable(
                    onClickLabel = "Search ${link.shop} for ${nomination.title}",
                    role = Role.Button
                ) {
                    // The E2E check (e2e/buy-links.sh) reads this line: the system log hides the link's path.
                    println("BookAwards: opening ${link.url}")
                    uriHandler.openUri(link.url)
                },
                headlineContent = { Text(link.shop) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
            )
        }
    }
}
