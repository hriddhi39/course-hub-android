package com.coursehub.hriddhi.lms.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Consistent Lucide-style rounded line icons (24dp viewport, 1.8f stroke, Round cap & join).
 */
object LucideIcons {
    private val StrokeBrush = SolidColor(Color.Black)
    private const val STROKE = 1.8f

    private fun lucide(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = "Lucide.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(block: PathBuilder.() -> Unit) {
        path(
            fill = null,
            stroke = StrokeBrush,
            strokeLineWidth = STROKE,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    private fun ImageVector.Builder.circleStroke(cx: Float, cy: Float, r: Float) {
        strokePath {
            moveTo(cx + r, cy)
            arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = false, dx1 = -2f * r, dy1 = 0f)
            arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = false, dx1 = 2f * r, dy1 = 0f)
        }
    }

    private fun ImageVector.Builder.roundRectStroke(x: Float, y: Float, w: Float, h: Float, r: Float) {
        strokePath {
            moveTo(x + r, y)
            horizontalLineTo(x + w - r)
            arcTo(r, r, 0f, false, true, x + w, y + r)
            verticalLineTo(y + h - r)
            arcTo(r, r, 0f, false, true, x + w - r, y + h)
            horizontalLineTo(x + r)
            arcTo(r, r, 0f, false, true, x, y + h - r)
            verticalLineTo(y + r)
            arcTo(r, r, 0f, false, true, x + r, y)
            close()
        }
    }

    val House: ImageVector by lazy {
        lucide("House") {
            strokePath {
                moveTo(3f, 10f)
                arcTo(2f, 2f, 0f, false, true, 3.709f, 8.472f)
                lineTo(10.709f, 2.712f)
                arcTo(2f, 2f, 0f, false, true, 13.291f, 2.712f)
                lineTo(20.291f, 8.472f)
                arcTo(2f, 2f, 0f, false, true, 21f, 10f)
                verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                close()
            }
            strokePath {
                moveTo(15f, 21f)
                verticalLineTo(13f)
                arcTo(1f, 1f, 0f, false, false, 14f, 12f)
                horizontalLineTo(10f)
                arcTo(1f, 1f, 0f, false, false, 9f, 13f)
                verticalLineTo(21f)
            }
        }
    }

    val Compass: ImageVector by lazy {
        lucide("Compass") {
            circleStroke(12f, 12f, 10f)
            strokePath {
                moveTo(16.24f, 7.76f)
                lineTo(14.12f, 14.12f)
                lineTo(7.76f, 16.24f)
                lineTo(9.88f, 9.88f)
                close()
            }
        }
    }

    val FileText: ImageVector by lazy {
        lucide("FileText") {
            strokePath {
                moveTo(15f, 2f)
                horizontalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 4f, 4f)
                verticalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 6f, 22f)
                horizontalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 20f, 20f)
                verticalLineTo(7f)
                close()
            }
            strokePath {
                moveTo(14f, 2f)
                verticalLineTo(6f)
                arcTo(2f, 2f, 0f, false, false, 16f, 8f)
                horizontalLineTo(20f)
            }
            strokePath {
                moveTo(10f, 9f); horizontalLineTo(8f)
                moveTo(16f, 13f); horizontalLineTo(8f)
                moveTo(16f, 17f); horizontalLineTo(8f)
            }
        }
    }

    val ShieldUser: ImageVector by lazy {
        lucide("ShieldUser") {
            strokePath {
                moveTo(20f, 13f)
                curveTo(20f, 18f, 16.5f, 20.5f, 12.34f, 21.95f)
                arcTo(1f, 1f, 0f, false, true, 11.66f, 21.95f)
                curveTo(7.5f, 20.5f, 4f, 18f, 4f, 13f)
                verticalLineTo(6f)
                arcTo(1f, 1f, 0f, false, true, 5f, 5f)
                curveTo(7f, 5f, 9.5f, 3.8f, 11.24f, 2.28f)
                arcTo(1.17f, 1.17f, 0f, false, true, 12.76f, 2.28f)
                curveTo(14.51f, 3.81f, 17f, 5f, 19f, 5f)
                arcTo(1f, 1f, 0f, false, true, 20f, 6f)
                close()
            }
            circleStroke(12f, 10.2f, 2.6f)
            strokePath {
                moveTo(7.6f, 17.5f)
                curveTo(8.5f, 15.6f, 10.1f, 14.8f, 12f, 14.8f)
                curveTo(13.9f, 14.8f, 15.5f, 15.6f, 16.4f, 17.5f)
            }
        }
    }

    val SlidersHorizontal: ImageVector by lazy {
        lucide("SlidersHorizontal") {
            strokePath {
                moveTo(21f, 4f); horizontalLineTo(14f)
                moveTo(10f, 4f); horizontalLineTo(3f)
                moveTo(21f, 12f); horizontalLineTo(12f)
                moveTo(8f, 12f); horizontalLineTo(3f)
                moveTo(21f, 20f); horizontalLineTo(16f)
                moveTo(12f, 20f); horizontalLineTo(3f)
                moveTo(14f, 2f); verticalLineTo(6f)
                moveTo(8f, 10f); verticalLineTo(14f)
                moveTo(16f, 18f); verticalLineTo(22f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        lucide("Eye") {
            strokePath {
                moveTo(2.062f, 12.348f)
                arcTo(1f, 1f, 0f, false, true, 2.062f, 11.652f)
                curveTo(3.55f, 7.82f, 7.36f, 5f, 12f, 5f)
                curveTo(16.64f, 5f, 20.45f, 7.82f, 21.938f, 11.652f)
                arcTo(1f, 1f, 0f, false, true, 21.938f, 12.348f)
                curveTo(20.45f, 16.18f, 16.64f, 19f, 12f, 19f)
                curveTo(7.36f, 19f, 3.55f, 16.18f, 2.062f, 12.348f)
                close()
            }
            circleStroke(12f, 12f, 3f)
        }
    }

    val Bell: ImageVector by lazy {
        lucide("Bell") {
            strokePath {
                moveTo(6f, 8f)
                arcTo(6f, 6f, 0f, false, true, 18f, 8f)
                curveTo(18f, 15f, 21f, 17f, 21f, 17f)
                horizontalLineTo(3f)
                curveTo(3f, 17f, 6f, 15f, 6f, 8f)
            }
            strokePath {
                moveTo(10.268f, 21f)
                arcTo(2f, 2f, 0f, false, false, 13.732f, 21f)
            }
        }
    }

    val RotateCw: ImageVector by lazy {
        lucide("RotateCw") {
            strokePath {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 18.36f, 5.64f)
                lineTo(21f, 8f)
            }
            strokePath {
                moveTo(21f, 3f); verticalLineTo(8f); horizontalLineTo(16f)
            }
        }
    }

    val GraduationCap: ImageVector by lazy {
        lucide("GraduationCap") {
            strokePath {
                moveTo(21.42f, 10.922f)
                arcTo(1f, 1f, 0f, false, false, 21.42f, 9.078f)
                lineTo(12.83f, 5.18f)
                arcTo(2f, 2f, 0f, false, false, 11.17f, 5.18f)
                lineTo(2.58f, 9.078f)
                arcTo(1f, 1f, 0f, false, false, 2.58f, 10.922f)
                lineTo(11.17f, 14.82f)
                arcTo(2f, 2f, 0f, false, false, 12.83f, 14.82f)
                close()
            }
            strokePath { moveTo(22f, 10f); verticalLineTo(16f) }
            strokePath {
                moveTo(6f, 12.5f); verticalLineTo(16f)
                curveTo(6f, 17.66f, 8.69f, 19f, 12f, 19f)
                curveTo(15.31f, 19f, 18f, 17.66f, 18f, 16f)
                verticalLineTo(12.5f)
            }
        }
    }

    val Headset: ImageVector by lazy {
        lucide("Headset") {
            strokePath {
                moveTo(3f, 14f); verticalLineTo(11f)
                arcTo(9f, 9f, 0f, false, true, 21f, 11f)
                verticalLineTo(14f)
            }
            strokePath {
                moveTo(21f, 14f)
                arcTo(2f, 2f, 0f, false, true, 19f, 16f)
                horizontalLineTo(18f)
                arcTo(1f, 1f, 0f, false, true, 17f, 15f)
                verticalLineTo(12f)
                arcTo(1f, 1f, 0f, false, true, 18f, 11f)
                horizontalLineTo(21f)
            }
            strokePath {
                moveTo(3f, 14f)
                arcTo(2f, 2f, 0f, false, false, 5f, 16f)
                horizontalLineTo(6f)
                arcTo(1f, 1f, 0f, false, false, 7f, 15f)
                verticalLineTo(12f)
                arcTo(1f, 1f, 0f, false, false, 6f, 11f)
                horizontalLineTo(3f)
            }
            strokePath {
                moveTo(19f, 16f); verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, true, 17f, 20f)
                horizontalLineTo(13f)
            }
        }
    }

    val MessageCircle: ImageVector by lazy {
        lucide("MessageCircle") {
            strokePath {
                moveTo(7.9f, 20f)
                arcTo(9f, 9f, 0f, true, false, 4f, 16.1f)
                lineTo(2f, 22f)
                close()
            }
        }
    }

    val BookOpen: ImageVector by lazy {
        lucide("BookOpen") {
            strokePath { moveTo(12f, 7f); verticalLineTo(21f) }
            strokePath {
                moveTo(3f, 18f)
                arcTo(1f, 1f, 0f, false, true, 2f, 17f)
                verticalLineTo(4f)
                arcTo(1f, 1f, 0f, false, true, 3f, 3f)
                horizontalLineTo(8f)
                arcTo(4f, 4f, 0f, false, true, 12f, 7f)
                arcTo(4f, 4f, 0f, false, true, 16f, 3f)
                horizontalLineTo(21f)
                arcTo(1f, 1f, 0f, false, true, 22f, 4f)
                verticalLineTo(17f)
                arcTo(1f, 1f, 0f, false, true, 21f, 18f)
                horizontalLineTo(15f)
                arcTo(3f, 3f, 0f, false, false, 12f, 21f)
                arcTo(3f, 3f, 0f, false, false, 9f, 18f)
                close()
            }
        }
    }

    val Search: ImageVector by lazy {
        lucide("Search") {
            circleStroke(11f, 11f, 7.5f)
            strokePath { moveTo(21f, 21f); lineTo(16.65f, 16.65f) }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        lucide("ChevronLeft") {
            strokePath { moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f) }
        }
    }

    val ChevronRight: ImageVector by lazy {
        lucide("ChevronRight") {
            strokePath { moveTo(9f, 18f); lineTo(15f, 12f); lineTo(9f, 6f) }
        }
    }

    val Moon: ImageVector by lazy {
        lucide("Moon") {
            strokePath {
                moveTo(12f, 3f)
                arcTo(6f, 6f, 0f, false, false, 21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 12f, 3f)
                close()
            }
        }
    }

    val Layers: ImageVector by lazy {
        lucide("Layers") {
            strokePath { moveTo(12f, 2f); lineTo(2f, 7f); lineTo(12f, 12f); lineTo(22f, 7f); close() }
            strokePath { moveTo(2f, 12f); lineTo(12f, 17f); lineTo(22f, 12f) }
            strokePath { moveTo(2f, 17f); lineTo(12f, 22f); lineTo(22f, 17f) }
        }
    }

    val Droplet: ImageVector by lazy {
        lucide("Droplet") {
            strokePath {
                moveTo(12f, 2.69f)
                lineTo(17.66f, 8.35f)
                arcTo(8f, 8f, 0f, true, true, 6.34f, 8.35f)
                close()
            }
        }
    }

    val Vibrate: ImageVector by lazy {
        lucide("Vibrate") {
            roundRectStroke(8f, 5f, 8f, 14f, 1.5f)
            strokePath {
                moveTo(2f, 9f); lineTo(4f, 11f); lineTo(2f, 13f); lineTo(4f, 15f)
                moveTo(22f, 9f); lineTo(20f, 11f); lineTo(22f, 13f); lineTo(20f, 15f)
            }
        }
    }

    val AlignLeft: ImageVector by lazy {
        lucide("AlignLeft") {
            strokePath {
                moveTo(4f, 7f); horizontalLineTo(20f)
                moveTo(4f, 12f); horizontalLineTo(14f)
                moveTo(4f, 17f); horizontalLineTo(18f)
            }
        }
    }

    val Megaphone: ImageVector by lazy {
        lucide("Megaphone") {
            strokePath { moveTo(3f, 11f); lineTo(18f, 5f); verticalLineTo(19f); lineTo(3f, 13f); close() }
            strokePath { moveTo(11.6f, 16.4f); arcTo(3f, 3f, 0f, false, true, 5.8f, 14.8f) }
        }
    }

    val HardDrive: ImageVector by lazy {
        lucide("HardDrive") {
            strokePath {
                moveTo(22f, 12f); horizontalLineTo(2f)
                moveTo(5.45f, 5.11f); lineTo(2f, 12f); verticalLineTo(18f)
                arcTo(2f, 2f, 0f, false, false, 4f, 20f)
                horizontalLineTo(20f)
                arcTo(2f, 2f, 0f, false, false, 22f, 18f)
                verticalLineTo(12f); lineTo(18.55f, 5.11f)
                arcTo(2f, 2f, 0f, false, false, 16.76f, 4f)
                horizontalLineTo(7.24f)
                arcTo(2f, 2f, 0f, false, false, 5.45f, 5.11f)
                close()
            }
            strokePath { moveTo(6f, 16f); horizontalLineTo(6.01f); moveTo(10f, 16f); horizontalLineTo(10.01f) }
        }
    }

    val Download: ImageVector by lazy {
        lucide("Download") {
            strokePath {
                moveTo(21f, 15f); verticalLineTo(19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(15f)
            }
            strokePath { moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f); moveTo(12f, 15f); verticalLineTo(3f) }
        }
    }

    val LogOut: ImageVector by lazy {
        lucide("LogOut") {
            strokePath {
                moveTo(9f, 21f); horizontalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 3f)
                horizontalLineTo(9f)
            }
            strokePath { moveTo(16f, 17f); lineTo(21f, 12f); lineTo(16f, 7f); moveTo(21f, 12f); horizontalLineTo(9f) }
        }
    }

    val IdCard: ImageVector by lazy {
        lucide("IdCard") {
            roundRectStroke(2f, 5f, 20f, 14f, 2.5f)
            circleStroke(8.5f, 10.8f, 1.8f)
            strokePath {
                moveTo(5.8f, 15.6f)
                curveTo(6.4f, 14.3f, 7.4f, 13.8f, 8.5f, 13.8f)
                curveTo(9.6f, 13.8f, 10.6f, 14.3f, 11.2f, 15.6f)
                moveTo(14.5f, 10f); horizontalLineTo(18.5f)
                moveTo(14.5f, 14f); horizontalLineTo(17.5f)
            }
        }
    }

    val BadgeCheck: ImageVector by lazy {
        lucide("BadgeCheck") {
            circleStroke(12f, 12f, 9f)
            strokePath { moveTo(9f, 12f); lineTo(11f, 14f); lineTo(15f, 10f) }
        }
    }

    val Bookmark: ImageVector by lazy {
        lucide("Bookmark") {
            strokePath {
                moveTo(19f, 21f); lineTo(12f, 17f); lineTo(5f, 21f)
                verticalLineTo(5f)
                arcTo(2f, 2f, 0f, false, true, 7f, 3f)
                horizontalLineTo(17f)
                arcTo(2f, 2f, 0f, false, true, 19f, 5f)
                close()
            }
        }
    }

    val PlayFilled: ImageVector by lazy {
        lucide("PlayFilled") {
            path(fill = StrokeBrush) { moveTo(8f, 5.5f); lineTo(19f, 12f); lineTo(8f, 18.5f); close() }
        }
    }

    val Send: ImageVector by lazy {
        lucide("Send") {
            strokePath { moveTo(22f, 2f); lineTo(11f, 13f) }
            strokePath { moveTo(22f, 2f); lineTo(15f, 22f); lineTo(11f, 13f); lineTo(2f, 9f); close() }
        }
    }

    val ImageIcon: ImageVector by lazy {
        lucide("ImageIcon") {
            roundRectStroke(3f, 3f, 18f, 18f, 2.5f)
            circleStroke(9f, 9f, 1.8f)
            strokePath { moveTo(21f, 15f); lineTo(16f, 10f); lineTo(5f, 21f) }
        }
    }

    val ZoomIn: ImageVector by lazy {
        lucide("ZoomIn") {
            circleStroke(11f, 11f, 7.5f)
            strokePath { moveTo(21f, 21f); lineTo(16.65f, 16.65f); moveTo(11f, 8f); verticalLineTo(14f); moveTo(8f, 11f); horizontalLineTo(14f) }
        }
    }

    val ZoomOut: ImageVector by lazy {
        lucide("ZoomOut") {
            circleStroke(11f, 11f, 7.5f)
            strokePath { moveTo(21f, 21f); lineTo(16.65f, 16.65f); moveTo(8f, 11f); horizontalLineTo(14f) }
        }
    }
}
