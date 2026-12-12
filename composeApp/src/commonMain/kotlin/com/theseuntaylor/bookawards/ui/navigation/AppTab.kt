package com.theseuntaylor.bookawards.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.graphics.vector.ImageVector
import com.theseuntaylor.bookawards.FeatureFlags

enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    LIBRARY("Library", Icons.AutoMirrored.Filled.List),
    THEATRE("Theatre", TheatreMask);

    companion object {
        /** The tabs this build shows. */
        val available: List<AppTab> = entries.filter { it != THEATRE || FeatureFlags.theatre }
    }
}
