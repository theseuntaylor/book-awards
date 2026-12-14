package com.theseuntaylor.bookawards.ui.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A theatre mask for the Theatre tab. Drawn here because the project only has material-icons-core. */
val TheatreMask: ImageVector by lazy {
    ImageVector.Builder(name = "TheatreMask", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        // Even-odd fill cuts the eyes and smile out of the face.
        .path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
            // Face
            moveTo(4f, 3f)
            horizontalLineTo(20f)
            verticalLineTo(10f)
            curveTo(20f, 15.5f, 16.4f, 20f, 12f, 20f)
            curveTo(7.6f, 20f, 4f, 15.5f, 4f, 10f)
            close()
            // Eyes
            moveTo(7f, 8.5f)
            curveTo(7.6f, 7.3f, 9.4f, 7.3f, 10f, 8.5f)
            curveTo(9.4f, 9.9f, 7.6f, 9.9f, 7f, 8.5f)
            close()
            moveTo(14f, 8.5f)
            curveTo(14.6f, 7.3f, 16.4f, 7.3f, 17f, 8.5f)
            curveTo(16.4f, 9.9f, 14.6f, 9.9f, 14f, 8.5f)
            close()
            // Smile
            moveTo(8f, 12.5f)
            horizontalLineTo(16f)
            curveTo(15.4f, 14.9f, 13.8f, 16.5f, 12f, 16.5f)
            curveTo(10.2f, 16.5f, 8.6f, 14.9f, 8f, 12.5f)
            close()
        }
        .build()
}
