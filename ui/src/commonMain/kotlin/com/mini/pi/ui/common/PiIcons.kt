package com.mini.pi.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal object PiIcons {
    val Send: ImageVector = strokeIcon("PiSend") {
        moveTo(12f, 19f)
        lineTo(12f, 5f)
        moveTo(5f, 12f)
        lineTo(12f, 5f)
        lineTo(19f, 12f)
    }

    val Stop: ImageVector = strokeIcon("PiStop") {
        moveTo(7f, 7f)
        lineTo(17f, 7f)
        lineTo(17f, 17f)
        lineTo(7f, 17f)
        close()
    }

    val Add: ImageVector = strokeIcon("PiAdd") {
        moveTo(12f, 5f)
        lineTo(12f, 19f)
        moveTo(5f, 12f)
        lineTo(19f, 12f)
    }

    val Settings: ImageVector = strokeIcon("PiSettings") {
        moveTo(4f, 6f)
        lineTo(20f, 6f)
        moveTo(9f, 3f)
        lineTo(9f, 9f)
        moveTo(4f, 12f)
        lineTo(20f, 12f)
        moveTo(15f, 9f)
        lineTo(15f, 15f)
        moveTo(4f, 18f)
        lineTo(20f, 18f)
        moveTo(7f, 15f)
        lineTo(7f, 21f)
    }

    val Sessions: ImageVector = strokeIcon("PiSessions") {
        moveTo(4f, 6f)
        lineTo(4.01f, 6f)
        moveTo(8f, 6f)
        lineTo(20f, 6f)
        moveTo(4f, 12f)
        lineTo(4.01f, 12f)
        moveTo(8f, 12f)
        lineTo(20f, 12f)
        moveTo(4f, 18f)
        lineTo(4.01f, 18f)
        moveTo(8f, 18f)
        lineTo(20f, 18f)
    }

    val ChevronLeft: ImageVector = strokeIcon("PiChevronLeft") {
        moveTo(15f, 5f)
        lineTo(8f, 12f)
        lineTo(15f, 19f)
    }

    val ChevronRight: ImageVector = strokeIcon("PiChevronRight") {
        moveTo(9f, 5f)
        lineTo(16f, 12f)
        lineTo(9f, 19f)
    }

    val ChevronDown: ImageVector = strokeIcon("PiChevronDown") {
        moveTo(5f, 9f)
        lineTo(12f, 16f)
        lineTo(19f, 9f)
    }

    val ArrowDown: ImageVector = strokeIcon("PiArrowDown") {
        moveTo(12f, 5f)
        lineTo(12f, 19f)
        moveTo(5f, 12f)
        lineTo(12f, 19f)
        lineTo(19f, 12f)
    }

    val Copy: ImageVector = strokeIcon("PiCopy") {
        moveTo(8f, 8f)
        lineTo(20f, 8f)
        lineTo(20f, 20f)
        lineTo(8f, 20f)
        close()
        moveTo(16f, 16f)
        lineTo(4f, 16f)
        lineTo(4f, 4f)
        lineTo(16f, 4f)
        lineTo(16f, 8f)
    }

    val Close: ImageVector = strokeIcon("PiClose") {
        moveTo(6f, 6f)
        lineTo(18f, 18f)
        moveTo(18f, 6f)
        lineTo(6f, 18f)
    }

    val Check: ImageVector = strokeIcon("PiCheck") {
        moveTo(5f, 12f)
        lineTo(10f, 17f)
        lineTo(19f, 7f)
    }

    val Warning: ImageVector = strokeIcon("PiWarning") {
        moveTo(12f, 4f)
        lineTo(21f, 20f)
        lineTo(3f, 20f)
        close()
        moveTo(12f, 10f)
        lineTo(12f, 14f)
        moveTo(12f, 17f)
        lineTo(12.01f, 17f)
    }

    val Terminal: ImageVector = strokeIcon("PiTerminal") {
        moveTo(3f, 7f)
        lineTo(3f, 17f)
        lineTo(21f, 17f)
        lineTo(21f, 7f)
        close()
        moveTo(7f, 11f)
        lineTo(10f, 13f)
        lineTo(7f, 15f)
        moveTo(13f, 15f)
        lineTo(17f, 15f)
    }

    val Refresh: ImageVector = strokeIcon("PiRefresh") {
        moveTo(4f, 9f)
        lineTo(20f, 9f)
        moveTo(17f, 5f)
        lineTo(21f, 9f)
        lineTo(17f, 13f)
        moveTo(20f, 15f)
        lineTo(4f, 15f)
        moveTo(7f, 11f)
        lineTo(3f, 15f)
        lineTo(7f, 19f)
    }

    val Back: ImageVector = strokeIcon("PiBack") {
        moveTo(19f, 12f)
        lineTo(5f, 12f)
        moveTo(12f, 19f)
        lineTo(5f, 12f)
        lineTo(12f, 5f)
    }

    val Eye: ImageVector = strokeIcon("PiEye") {
        moveTo(2f, 12f)
        curveTo(6f, 6f, 18f, 6f, 22f, 12f)
        curveTo(18f, 18f, 6f, 18f, 2f, 12f)
        close()
        moveTo(12f, 9.5f)
        curveTo(13.4f, 9.5f, 14.5f, 10.6f, 14.5f, 12f)
        curveTo(14.5f, 13.4f, 13.4f, 14.5f, 12f, 14.5f)
        curveTo(10.6f, 14.5f, 9.5f, 13.4f, 9.5f, 12f)
        curveTo(9.5f, 10.6f, 10.6f, 9.5f, 12f, 9.5f)
        close()
    }

    val EyeOff: ImageVector = strokeIcon("PiEyeOff") {
        moveTo(2f, 12f)
        curveTo(6f, 6f, 18f, 6f, 22f, 12f)
        curveTo(18f, 18f, 6f, 18f, 2f, 12f)
        close()
        moveTo(4f, 4f)
        lineTo(20f, 20f)
    }

    private fun strokeIcon(name: String, pathBuilder: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = pathBuilder,
            )
        }.build()
}
