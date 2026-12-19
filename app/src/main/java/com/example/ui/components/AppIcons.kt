package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight subset of Material 24x24 rounded icons replacing material-icons-extended
 * (eliminating ~12,000 unused icon classes from the APK and DEX).
 */
object AppIcons {

    val AddLink: ImageVector by lazy {
        icon("AddLink") {
            moveTo(8f, 11f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(2f)
            horizontalLineTo(8f)
            close()
            moveTo(20.1f, 12f)
            lineTo(20.1f, 12f)
            curveToRelative(0f, -2.5f, -2f, -4.5f, -4.5f, -4.5f)
            horizontalLineTo(12f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3.6f)
            curveToRelative(1.38f, 0f, 2.5f, 1.12f, 2.5f, 2.5f)
            curveToRelative(0f, 0.28f, -0.05f, 0.54f, -0.13f, 0.79f)
            lineToRelative(1.56f, 1.56f)
            curveTo(19.9f, 13.66f, 20.1f, 12.85f, 20.1f, 12f)
            close()
            moveTo(3.9f, 12f)
            curveToRelative(0f, -1.38f, 1.12f, -2.5f, 2.5f, -2.5f)
            horizontalLineTo(10f)
            verticalLineToRelative(-2f)
            horizontalLineTo(6.4f)
            curveToRelative(-2.5f, 0f, -4.5f, 2f, -4.5f, 4.5f)
            reflectiveCurveToRelative(2f, 4.5f, 4.5f, 4.5f)
            horizontalLineTo(10f)
            verticalLineToRelative(-2f)
            horizontalLineTo(6.4f)
            curveTo(5.02f, 14.5f, 3.9f, 13.38f, 3.9f, 12f)
            close()
            moveTo(19f, 16f)
            verticalLineToRelative(-3f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(-3f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-3f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(-2f)
            horizontalLineTo(19f)
            close()
        }
    }

    val DeleteOutline: ImageVector by lazy {
        icon("DeleteOutline") {
            moveTo(6f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(7f)
            horizontalLineTo(6f)
            verticalLineTo(19f)
            close()
            moveTo(8f, 9f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(10f)
            horizontalLineTo(8f)
            verticalLineTo(9f)
            close()
            moveTo(15.5f, 4f)
            lineToRelative(-1f, -1f)
            horizontalLineToRelative(-5f)
            lineToRelative(-1f, 1f)
            horizontalLineTo(5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(14f)
            verticalLineTo(4f)
            horizontalLineTo(15.5f)
            close()
        }
    }

    val FiberManualRecord: ImageVector by lazy {
        icon("FiberManualRecord") {
            moveTo(12f, 4f)
            curveTo(7.58f, 4f, 4f, 7.58f, 4f, 12f)
            reflectiveCurveToRelative(3.58f, 8f, 8f, 8f)
            reflectiveCurveToRelative(8f, -3.58f, 8f, -8f)
            reflectiveCurveTo(16.42f, 4f, 12f, 4f)
            close()
        }
    }

    val FolderOpen: ImageVector by lazy {
        icon("FolderOpen") {
            moveTo(20f, 6f)
            horizontalLineToRelative(-8f)
            lineToRelative(-2f, -2f)
            horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2.01f, 4.9f, 2.01f, 6f)
            lineTo(2f, 18f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(16f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
            close()
            moveTo(20f, 18f)
            horizontalLineTo(4f)
            verticalLineTo(8f)
            horizontalLineToRelative(16f)
            verticalLineTo(18f)
            close()
        }
    }

    val GridView: ImageVector by lazy {
        icon("GridView") {
            moveTo(3f, 3f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineTo(3f)
            horizontalLineTo(3f)
            close()
            moveTo(9f, 9f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineToRelative(4f)
            verticalLineTo(9f)
            close()
            moveTo(3f, 13f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-8f)
            horizontalLineTo(3f)
            close()
            moveTo(9f, 19f)
            horizontalLineTo(5f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(4f)
            verticalLineTo(19f)
            close()
            moveTo(13f, 3f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineTo(3f)
            horizontalLineTo(13f)
            close()
            moveTo(19f, 9f)
            horizontalLineToRelative(-4f)
            verticalLineTo(5f)
            horizontalLineToRelative(4f)
            verticalLineTo(9f)
            close()
            moveTo(13f, 13f)
            verticalLineToRelative(8f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-8f)
            horizontalLineTo(13f)
            close()
            moveTo(19f, 19f)
            horizontalLineToRelative(-4f)
            verticalLineToRelative(-4f)
            horizontalLineToRelative(4f)
            verticalLineTo(19f)
            close()
        }
    }

    val LiveTv: ImageVector by lazy {
        icon("LiveTv") {
            moveTo(21f, 6f)
            horizontalLineToRelative(-7.59f)
            lineToRelative(3.29f, -3.29f)
            lineTo(16f, 2f)
            lineToRelative(-4f, 4f)
            lineToRelative(-4f, -4f)
            lineToRelative(-0.71f, 0.71f)
            lineTo(10.59f, 6f)
            horizontalLineTo(3f)
            curveTo(1.9f, 6f, 1f, 6.9f, 1f, 8f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(18f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f)
            curveTo(23f, 6.9f, 22.1f, 6f, 21f, 6f)
            close()
            moveTo(21f, 20f)
            horizontalLineTo(3f)
            verticalLineTo(8f)
            horizontalLineToRelative(18f)
            verticalLineTo(20f)
            close()
            moveTo(9f, 10f)
            verticalLineToRelative(8f)
            lineToRelative(7f, -4f)
            lineTo(9f, 10f)
            close()
        }
    }

    val PictureInPictureAlt: ImageVector by lazy {
        icon("PictureInPictureAlt") {
            moveTo(19f, 11f)
            horizontalLineToRelative(-8f)
            verticalLineToRelative(6f)
            horizontalLineToRelative(8f)
            verticalLineTo(11f)
            close()
            moveTo(21f, 3f)
            horizontalLineTo(3f)
            curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(18f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(5f)
            curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f)
            close()
            moveTo(21f, 19.01f)
            horizontalLineTo(3f)
            verticalLineTo(4.99f)
            horizontalLineToRelative(18f)
            verticalLineTo(19.01f)
            close()
        }
    }

    val PlaylistPlay: ImageVector by lazy {
        icon("PlaylistPlay") {
            moveTo(3f, 10f)
            horizontalLineToRelative(11f)
            verticalLineToRelative(2f)
            horizontalLineTo(3f)
            close()
            moveTo(3f, 6f)
            horizontalLineToRelative(11f)
            verticalLineToRelative(2f)
            horizontalLineTo(3f)
            close()
            moveTo(3f, 14f)
            horizontalLineToRelative(7f)
            verticalLineToRelative(2f)
            horizontalLineTo(3f)
            close()
            moveTo(16f, 13f)
            verticalLineToRelative(8f)
            lineToRelative(6f, -4f)
            close()
        }
    }

    val Public: ImageVector by lazy {
        icon("Public") {
            moveTo(12f, 2f)
            curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.48f, 10f, 10f, 10f)
            reflectiveCurveToRelative(10f, -4.48f, 10f, -10f)
            reflectiveCurveTo(17.52f, 2f, 12f, 2f)
            close()
            moveTo(11f, 19.93f)
            curveToRelative(-3.95f, -0.49f, -7f, -3.85f, -7f, -7.93f)
            curveToRelative(0f, -0.62f, 0.08f, -1.21f, 0.21f, -1.79f)
            lineTo(9f, 15f)
            verticalLineToRelative(1f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            verticalLineTo(19.93f)
            close()
            moveTo(17.9f, 17.39f)
            curveToRelative(-0.26f, -0.81f, -1f, -1.39f, -1.9f, -1.39f)
            horizontalLineToRelative(-1f)
            verticalLineToRelative(-3f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            horizontalLineTo(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(2f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            verticalLineTo(7f)
            horizontalLineToRelative(2f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(4.59f)
            curveToRelative(2.93f, 1.19f, 5f, 4.06f, 5f, 7.41f)
            curveTo(20f, 14.08f, 19.2f, 15.97f, 17.9f, 17.39f)
            close()
        }
    }

    val StarOutline: ImageVector by lazy {
        icon("StarOutline") {
            moveTo(22f, 9.24f)
            lineToRelative(-7.19f, -0.62f)
            lineTo(12f, 2f)
            lineTo(9.19f, 8.63f)
            lineTo(2f, 9.24f)
            lineToRelative(5.46f, 4.73f)
            lineTo(5.82f, 21f)
            lineTo(12f, 17.27f)
            lineTo(18.18f, 21f)
            lineToRelative(-1.63f, -7.03f)
            lineTo(22f, 9.24f)
            close()
            moveTo(12f, 15.4f)
            lineToRelative(-3.76f, 2.27f)
            lineToRelative(1f, -4.28f)
            lineToRelative(-3.32f, -2.88f)
            lineToRelative(4.38f, -0.38f)
            lineTo(12f, 6.1f)
            lineToRelative(1.71f, 4.04f)
            lineToRelative(4.38f, 0.38f)
            lineToRelative(-3.32f, 2.88f)
            lineToRelative(1f, 4.28f)
            lineTo(12f, 15.4f)
            close()
        }
    }

    val SystemUpdate: ImageVector by lazy {
        icon("SystemUpdate") {
            moveTo(17f, 1.01f)
            lineTo(7f, 1f)
            curveTo(5.9f, 1f, 5f, 1.9f, 5f, 3f)
            verticalLineToRelative(18f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(10f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(3f)
            curveTo(19f, 1.9f, 18.1f, 1.01f, 17f, 1.01f)
            close()
            moveTo(17f, 19f)
            horizontalLineTo(7f)
            verticalLineTo(5f)
            horizontalLineToRelative(10f)
            verticalLineTo(19f)
            close()
            moveTo(16f, 13f)
            horizontalLineToRelative(-3f)
            verticalLineTo(8f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(5f)
            horizontalLineTo(8f)
            lineToRelative(4f, 4f)
            lineTo(16f, 13f)
            close()
        }
    }

    val Tv: ImageVector by lazy {
        icon("Tv") {
            moveTo(21f, 3f)
            horizontalLineTo(3f)
            curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(5f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(5f)
            curveToRelative(1.1f, 0f, 1.99f, -0.9f, 1.99f, -2f)
            lineTo(23f, 5f)
            curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f)
            close()
            moveTo(21f, 17f)
            horizontalLineTo(3f)
            verticalLineTo(5f)
            horizontalLineToRelative(18f)
            verticalLineTo(17f)
            close()
        }
    }

    val VideoLibrary: ImageVector by lazy {
        icon("VideoLibrary") {
            moveTo(4f, 6f)
            horizontalLineTo(2f)
            verticalLineToRelative(14f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(-2f)
            horizontalLineTo(4f)
            verticalLineTo(6f)
            close()
            moveTo(20f, 2f)
            horizontalLineTo(8f)
            curveTo(6.9f, 2f, 6f, 2.9f, 6f, 4f)
            verticalLineToRelative(12f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(12f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(4f)
            curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f)
            close()
            moveTo(12f, 14.5f)
            verticalLineToRelative(-9f)
            lineToRelative(6f, 4.5f)
            lineTo(12f, 14.5f)
            close()
        }
    }

    val ViewList: ImageVector by lazy {
        icon("ViewList") {
            moveTo(3f, 14f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-4f)
            horizontalLineTo(3f)
            verticalLineTo(14f)
            close()
            moveTo(3f, 19f)
            horizontalLineToRelative(4f)
            verticalLineToRelative(-4f)
            horizontalLineTo(3f)
            verticalLineTo(19f)
            close()
            moveTo(3f, 9f)
            horizontalLineToRelative(4f)
            verticalLineTo(5f)
            horizontalLineTo(3f)
            verticalLineTo(9f)
            close()
            moveTo(8f, 14f)
            horizontalLineToRelative(13f)
            verticalLineToRelative(-4f)
            horizontalLineTo(8f)
            verticalLineTo(14f)
            close()
            moveTo(8f, 19f)
            horizontalLineToRelative(13f)
            verticalLineToRelative(-4f)
            horizontalLineTo(8f)
            verticalLineTo(19f)
            close()
            moveTo(8f, 5f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(13f)
            verticalLineTo(5f)
            horizontalLineTo(8f)
            close()
        }
    }

    val WarningAmber: ImageVector by lazy {
        icon("WarningAmber") {
            moveTo(12f, 5.99f)
            lineTo(19.53f, 19f)
            horizontalLineTo(4.47f)
            lineTo(12f, 5.99f)
            moveTo(12f, 2f)
            lineTo(1f, 21f)
            horizontalLineToRelative(22f)
            lineTo(12f, 2f)
            close()
            moveTo(13f, 16f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineTo(16f)
            close()
            moveTo(13f, 10f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineTo(10f)
            close()
        }
    }

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero,
            pathBuilder = block
        ).build()
    }
}
