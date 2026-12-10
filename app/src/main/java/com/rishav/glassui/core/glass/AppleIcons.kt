package com.rishav.glassui.core.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal object AppleIcons {
    val ChevronLeft: ImageVector by lazy {
        strokeIcon("ChevronLeft", lineWidth = 2.4f) {
            moveTo(14.5f, 5.5f)
            lineTo(8.5f, 12f)
            lineTo(14.5f, 18.5f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight", lineWidth = 2.4f) {
            moveTo(9.5f, 5.5f)
            lineTo(15.5f, 12f)
            lineTo(9.5f, 18.5f)
        }
    }

    val Bell: ImageVector by lazy {
        filledIcon("Bell") {
            moveTo(12f, 2.5f)
            curveTo(8.7f, 2.5f, 6.2f, 5.1f, 6.2f, 8.5f)
            verticalLineTo(13.8f)
            lineTo(4.4f, 16.4f)
            curveTo(4.0f, 17.0f, 4.4f, 17.8f, 5.2f, 17.8f)
            horizontalLineTo(18.8f)
            curveTo(19.6f, 17.8f, 20.0f, 17.0f, 19.6f, 16.4f)
            lineTo(17.8f, 13.8f)
            verticalLineTo(8.5f)
            curveTo(17.8f, 5.1f, 15.3f, 2.5f, 12f, 2.5f)
            close()
            moveTo(10f, 19.2f)
            curveTo(10.2f, 20.4f, 11.0f, 21.3f, 12f, 21.3f)
            curveTo(13.0f, 21.3f, 13.8f, 20.4f, 14f, 19.2f)
            close()
        }
    }

    val Accessibility: ImageVector by lazy {
        filledIcon("Accessibility") {
            // Head
            moveTo(12f, 3.2f)
            arcTo(2.0f, 2.0f, 0f, true, true, 11.99f, 3.2f)
            close()
            // Stretched arms + torso + legs
            moveTo(4.5f, 8.4f)
            lineTo(19.5f, 8.4f)
            arcTo(1.0f, 1.0f, 0f, false, true, 19.5f, 10.4f)
            lineTo(14.5f, 10.4f)
            lineTo(14.5f, 14.5f)
            lineTo(16.6f, 20.4f)
            arcTo(1.0f, 1.0f, 0f, false, true, 14.7f, 21.1f)
            lineTo(12.6f, 15.5f)
            horizontalLineTo(11.4f)
            lineTo(9.3f, 21.1f)
            arcTo(1.0f, 1.0f, 0f, false, true, 7.4f, 20.4f)
            lineTo(9.5f, 14.5f)
            verticalLineTo(10.4f)
            lineTo(4.5f, 10.4f)
            arcTo(1.0f, 1.0f, 0f, false, true, 4.5f, 8.4f)
            close()
        }
    }

    val BoltBattery: ImageVector by lazy {
        filledIcon("BoltBattery") {
            moveTo(13.4f, 2.5f)
            lineTo(6.5f, 13.2f)
            horizontalLineTo(11.4f)
            lineTo(10.2f, 21.5f)
            lineTo(17.5f, 10.8f)
            horizontalLineTo(12.6f)
            close()
        }
    }

    val WidgetGrid: ImageVector by lazy {
        filledIcon("WidgetGrid") {
            moveTo(4f, 5.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 4f)
            horizontalLineTo(9.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 11f, 5.5f)
            verticalLineTo(9.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 9.5f, 11f)
            horizontalLineTo(5.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 4f, 9.5f)
            close()
            moveTo(13f, 5.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 14.5f, 4f)
            horizontalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 20f, 5.5f)
            verticalLineTo(9.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 11f)
            horizontalLineTo(14.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 13f, 9.5f)
            close()
            moveTo(4f, 14.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 13f)
            horizontalLineTo(9.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 11f, 14.5f)
            verticalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 9.5f, 20f)
            horizontalLineTo(5.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 4f, 18.5f)
            close()
            moveTo(16.5f, 13f)
            arcTo(3.5f, 3.5f, 0f, true, true, 16.49f, 13f)
            close()
        }
    }

    val PhotoFrame: ImageVector by lazy {
        strokeIcon("PhotoFrame", lineWidth = 2.0f) {
            moveTo(5.5f, 4.5f)
            horizontalLineTo(18.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 20f, 6f)
            verticalLineTo(18f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 19.5f)
            horizontalLineTo(5.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 4f, 18f)
            verticalLineTo(6f)
            arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 4.5f)
            close()
            moveTo(5.5f, 16.5f)
            lineTo(10f, 12f)
            lineTo(13.5f, 15.2f)
            lineTo(16f, 12.8f)
            lineTo(19f, 16.2f)
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff", lineWidth = 2.0f) {
            moveTo(3.5f, 12f)
            curveTo(5.8f, 7.8f, 8.8f, 6.2f, 12f, 6.2f)
            curveTo(15.2f, 6.2f, 18.2f, 7.8f, 20.5f, 12f)
            moveTo(4f, 19.5f)
            lineTo(20f, 4.5f)
            moveTo(10.2f, 12f)
            arcTo(1.8f, 1.8f, 0f, true, true, 13.8f, 12f)
            arcTo(1.8f, 1.8f, 0f, true, true, 10.2f, 12f)
        }
    }

    val Swap: ImageVector by lazy {
        strokeIcon("Swap", lineWidth = 2.1f) {
            moveTo(4.5f, 8.5f)
            horizontalLineTo(19.5f)
            lineTo(16f, 5f)
            moveTo(19.5f, 15.5f)
            horizontalLineTo(4.5f)
            lineTo(8f, 19f)
        }
    }

    val Waveform: ImageVector by lazy {
        strokeIcon("Waveform", lineWidth = 2.2f) {
            moveTo(4.5f, 10f)
            verticalLineTo(14f)
            moveTo(8.2f, 7f)
            verticalLineTo(17f)
            moveTo(12f, 4.5f)
            verticalLineTo(19.5f)
            moveTo(15.8f, 7.5f)
            verticalLineTo(16.5f)
            moveTo(19.5f, 10f)
            verticalLineTo(14f)
        }
    }

    val LandscapeScreen: ImageVector by lazy {
        strokeIcon("LandscapeScreen", lineWidth = 2.0f) {
            moveTo(3f, 7.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 4.5f, 6f)
            horizontalLineTo(19.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 21f, 7.5f)
            verticalLineTo(16.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 18f)
            horizontalLineTo(4.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 3f, 16.5f)
            close()
            moveTo(9f, 9f)
            horizontalLineTo(15f)
        }
    }

    val PlayVideo: ImageVector by lazy {
        filledIcon("PlayVideo") {
            moveTo(8f, 5.2f)
            lineTo(19.2f, 12f)
            lineTo(8f, 18.8f)
            close()
        }
    }

    val Phone: ImageVector by lazy {
        filledIcon("Phone") {
            moveTo(6.6f, 10.8f)
            curveTo(8.0f, 13.6f, 10.4f, 16.0f, 13.2f, 17.4f)
            lineTo(15.4f, 15.2f)
            curveTo(15.7f, 14.9f, 16.1f, 14.8f, 16.5f, 14.9f)
            curveTo(17.7f, 15.3f, 18.9f, 15.5f, 20.1f, 15.5f)
            curveTo(20.6f, 15.5f, 21f, 15.9f, 21f, 16.4f)
            verticalLineTo(20f)
            curveTo(21f, 20.6f, 20.6f, 21f, 20f, 21f)
            curveTo(10.6f, 21f, 3f, 13.4f, 3f, 4f)
            curveTo(3f, 3.4f, 3.4f, 3f, 4f, 3f)
            horizontalLineTo(7.6f)
            curveTo(8.1f, 3f, 8.5f, 3.4f, 8.5f, 3.9f)
            curveTo(8.5f, 5.1f, 8.7f, 6.3f, 9.1f, 7.5f)
            curveTo(9.2f, 7.9f, 9.1f, 8.3f, 8.8f, 8.6f)
            close()
        }
    }

    val Timer: ImageVector by lazy {
        strokeIcon("Timer", lineWidth = 2.0f) {
            moveTo(9.5f, 3.5f)
            horizontalLineTo(14.5f)
            moveTo(12f, 9f)
            verticalLineTo(13.5f)
            lineTo(15f, 15.5f)
            moveTo(12f, 6.2f)
            arcTo(7.2f, 7.2f, 0f, true, true, 11.99f, 6.2f)
        }
    }

    val Car: ImageVector by lazy {
        filledIcon("Car") {
            moveTo(6.2f, 6.2f)
            lineTo(4.5f, 11f)
            verticalLineTo(17.5f)
            horizontalLineTo(6.5f)
            verticalLineTo(15.8f)
            horizontalLineTo(17.5f)
            verticalLineTo(17.5f)
            horizontalLineTo(19.5f)
            verticalLineTo(11f)
            lineTo(17.8f, 6.2f)
            arcTo(1.5f, 1.5f, 0f, false, false, 16.4f, 5.2f)
            horizontalLineTo(7.6f)
            arcTo(1.5f, 1.5f, 0f, false, false, 6.2f, 6.2f)
            close()
            moveTo(7.3f, 7.2f)
            horizontalLineTo(16.7f)
            lineTo(17.7f, 10.5f)
            horizontalLineTo(6.3f)
            close()
            moveTo(6.8f, 12.2f)
            horizontalLineTo(9.2f)
            verticalLineTo(13.8f)
            horizontalLineTo(6.8f)
            close()
            moveTo(14.8f, 12.2f)
            horizontalLineTo(17.2f)
            verticalLineTo(13.8f)
            horizontalLineTo(14.8f)
            close()
        }
    }

    val NavArrow: ImageVector by lazy {
        filledIcon("NavArrow") {
            moveTo(20.2f, 3.8f)
            lineTo(3.5f, 10.6f)
            lineTo(10.8f, 13.2f)
            lineTo(13.4f, 20.5f)
            close()
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download", lineWidth = 2.1f) {
            moveTo(12f, 4f)
            verticalLineTo(14.8f)
            moveTo(8f, 11.2f)
            lineTo(12f, 15.2f)
            lineTo(16f, 11.2f)
            moveTo(4.5f, 17f)
            verticalLineTo(18.8f)
            arcTo(1.2f, 1.2f, 0f, false, false, 5.7f, 20f)
            horizontalLineTo(18.3f)
            arcTo(1.2f, 1.2f, 0f, false, false, 19.5f, 18.8f)
            verticalLineTo(17f)
        }
    }

    val SplitBubble: ImageVector by lazy {
        filledIcon("SplitBubble") {
            moveTo(5.8f, 8.5f)
            horizontalLineTo(12.2f)
            arcTo(3.5f, 3.5f, 0f, false, true, 12.2f, 15.5f)
            horizontalLineTo(5.8f)
            arcTo(3.5f, 3.5f, 0f, false, true, 5.8f, 8.5f)
            close()
            moveTo(18.2f, 8.5f)
            arcTo(3.5f, 3.5f, 0f, true, true, 18.19f, 8.5f)
            close()
        }
    }

    val Shield: ImageVector by lazy {
        filledIcon("Shield") {
            moveTo(12f, 3.0f)
            lineTo(4.5f, 6.2f)
            verticalLineTo(11.6f)
            curveTo(4.5f, 16.4f, 7.7f, 20.4f, 12f, 21.5f)
            curveTo(16.3f, 20.4f, 19.5f, 16.4f, 19.5f, 11.6f)
            verticalLineTo(6.2f)
            close()
        }
    }

    val Lock: ImageVector by lazy {
        filledIcon("Lock") {
            moveTo(7.5f, 10.5f)
            verticalLineTo(8.2f)
            curveTo(7.5f, 5.4f, 9.5f, 3.5f, 12f, 3.5f)
            curveTo(14.5f, 3.5f, 16.5f, 5.4f, 16.5f, 8.2f)
            verticalLineTo(10.5f)
            horizontalLineTo(18f)
            arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 12f)
            verticalLineTo(19f)
            arcTo(1.5f, 1.5f, 0f, false, true, 18f, 20.5f)
            horizontalLineTo(6f)
            arcTo(1.5f, 1.5f, 0f, false, true, 4.5f, 19f)
            verticalLineTo(12f)
            arcTo(1.5f, 1.5f, 0f, false, true, 6f, 10.5f)
            close()
            moveTo(9.5f, 10.5f)
            horizontalLineTo(14.5f)
            verticalLineTo(8.2f)
            curveTo(14.5f, 6.6f, 13.4f, 5.5f, 12f, 5.5f)
            curveTo(10.6f, 5.5f, 9.5f, 6.6f, 9.5f, 8.2f)
            close()
        }
    }

    val Layers: ImageVector by lazy {
        strokeIcon("Layers", lineWidth = 2.0f) {
            moveTo(4f, 9.5f)
            lineTo(12f, 5f)
            lineTo(20f, 9.5f)
            lineTo(12f, 14f)
            close()
            moveTo(5.2f, 14.5f)
            lineTo(12f, 18.3f)
            lineTo(18.8f, 14.5f)
        }
    }

    val Tune: ImageVector by lazy {
        strokeIcon("Tune", lineWidth = 2.0f) {
            moveTo(4f, 7.5f)
            horizontalLineTo(13f)
            moveTo(17f, 7.5f)
            horizontalLineTo(20f)
            moveTo(4f, 16.5f)
            horizontalLineTo(7f)
            moveTo(11f, 16.5f)
            horizontalLineTo(20f)
            moveTo(15f, 5.5f)
            verticalLineTo(9.5f)
            moveTo(9f, 14.5f)
            verticalLineTo(18.5f)
        }
    }

    val Bluetooth: ImageVector by lazy {
        strokeIcon("Bluetooth", lineWidth = 2.0f) {
            moveTo(7f, 7.5f)
            lineTo(16.5f, 16f)
            lineTo(12f, 20f)
            verticalLineTo(4f)
            lineTo(16.5f, 8f)
            lineTo(7f, 16.5f)
        }
    }

    val LowBattery: ImageVector by lazy {
        strokeIcon("LowBattery", lineWidth = 2.0f) {
            moveTo(3.5f, 8f)
            horizontalLineTo(18.5f)
            verticalLineTo(16f)
            horizontalLineTo(3.5f)
            close()
            moveTo(20.5f, 10.5f)
            verticalLineTo(13.5f)
            moveTo(7f, 10.5f)
            verticalLineTo(13.5f)
        }
    }

    val Flashlight: ImageVector by lazy {
        strokeIcon("Flashlight", lineWidth = 2.0f) {
            moveTo(8.5f, 4f)
            horizontalLineTo(15.5f)
            lineTo(14f, 8.5f)
            horizontalLineTo(10f)
            close()
            moveTo(10f, 8.5f)
            verticalLineTo(20f)
            horizontalLineTo(14f)
            verticalLineTo(8.5f)
        }
    }

    val Radar: ImageVector by lazy {
        strokeIcon("Radar", lineWidth = 2.0f) {
            moveTo(12f, 13.8f)
            arcTo(1.2f, 1.2f, 0f, true, true, 11.99f, 13.8f)
            moveTo(8.5f, 10.5f)
            arcTo(4.9f, 4.9f, 0f, false, true, 15.5f, 10.5f)
            moveTo(5.6f, 7.8f)
            arcTo(9.0f, 9.0f, 0f, false, true, 18.4f, 7.8f)
        }
    }

    val Unlock: ImageVector by lazy {
        strokeIcon("Unlock", lineWidth = 2.0f) {
            moveTo(8.5f, 10.5f)
            verticalLineTo(7.8f)
            curveTo(8.5f, 5.4f, 10.2f, 4f, 12.2f, 4f)
            curveTo(13.8f, 4f, 15.1f, 4.8f, 15.6f, 6.2f)
            moveTo(6.5f, 10.5f)
            horizontalLineTo(17.5f)
            verticalLineTo(19.5f)
            horizontalLineTo(6.5f)
            close()
        }
    }

    val PillWidget: ImageVector by lazy {
        strokeIcon("PillWidget", lineWidth = 2.0f) {
            moveTo(6.5f, 8f)
            horizontalLineTo(17.5f)
            arcTo(4f, 4f, 0f, true, true, 17.5f, 16f)
            horizontalLineTo(6.5f)
            arcTo(4f, 4f, 0f, true, true, 6.5f, 8f)
            close()
        }
    }

    val Clock: ImageVector by lazy {
        strokeIcon("Clock", lineWidth = 2.0f) {
            moveTo(12f, 4f)
            arcTo(8f, 8f, 0f, true, true, 11.99f, 4f)
            moveTo(12f, 7.5f)
            verticalLineTo(12.2f)
            lineTo(15.2f, 14f)
        }
    }

    val Alarm: ImageVector by lazy {
        strokeIcon("Alarm", lineWidth = 2.0f) {
            moveTo(12f, 5.5f)
            arcTo(7f, 7f, 0f, true, true, 11.99f, 5.5f)
            moveTo(5f, 4.5f)
            lineTo(7.8f, 3.2f)
            moveTo(19f, 4.5f)
            lineTo(16.2f, 3.2f)
            moveTo(12f, 8.8f)
            verticalLineTo(12.8f)
            lineTo(14.6f, 14.4f)
        }
    }

    private fun filledIcon(
        name: String,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.White),
            pathFillType = PathFillType.NonZero,
            pathBuilder = block,
        )
    }.build()

    private fun strokeIcon(
        name: String,
        lineWidth: Float,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = lineWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()
}
