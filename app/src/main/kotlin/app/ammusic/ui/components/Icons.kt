package app.ammusic.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val W = 1.7f

private class Part(val d: String, val fill: Boolean = false, val stroke: Float = W, val evenOdd: Boolean = false)

private fun icon(name: String, vararg parts: Part): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        parts.forEach { part ->
            addPath(
                pathData = addPathNodes(part.d),
                fill = if (part.fill) SolidColor(Color.Black) else null,
                stroke = if (part.stroke > 0f) SolidColor(Color.Black) else null,
                strokeLineWidth = part.stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathFillType = if (part.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            )
        }
    }.build()

private fun n(value: Float) = "%.2f".format(Locale.ROOT, value)

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${n(cx - r)} ${n(cy)} a${n(r)} ${n(r)} 0 1 0 ${n(2 * r)} 0 a${n(r)} ${n(r)} 0 1 0 ${n(-2 * r)} 0 Z"

private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${n(x + r)} ${n(y)} H${n(x + w - r)} A${n(r)} ${n(r)} 0 0 1 ${n(x + w)} ${n(y + r)} V${n(y + h - r)} " +
        "A${n(r)} ${n(r)} 0 0 1 ${n(x + w - r)} ${n(y + h)} H${n(x + r)} A${n(r)} ${n(r)} 0 0 1 ${n(x)} ${n(y + h - r)} " +
        "V${n(y + r)} A${n(r)} ${n(r)} 0 0 1 ${n(x + r)} ${n(y)} Z"

private fun gear(teeth: Int = 8, outer: Double = 9.2, inner: Double = 7.0): String {
    fun point(angle: Double, radius: Double) = "${n((12 + radius * cos(angle)).toFloat())} ${n((12 + radius * sin(angle)).toFloat())}"
    val pitch = 2 * PI / teeth
    val base = pitch * 0.29
    val top = pitch * 0.18
    val path = StringBuilder()
    for (tooth in 0 until teeth) {
        val center = tooth * pitch - PI / 2
        val start = point(center - base, inner)
        if (tooth == 0) path.append("M$start") else path.append(" A$inner $inner 0 0 1 $start")
        path.append(" L${point(center - top, outer)} A$outer $outer 0 0 1 ${point(center + top, outer)} L${point(center + base, inner)}")
    }
    path.append(" A$inner $inner 0 0 1 ${point(-PI / 2 - base, inner)} Z")
    return path.toString()
}

private const val HeartShape =
    "M12 20 C9.4 17.4 3.6 14 3.6 9.3 C3.6 6.6 5.55 4.7 8 4.7 C9.7 4.7 11.15 5.6 12 7.1 " +
        "C12.85 5.6 14.3 4.7 16 4.7 C18.45 4.7 20.4 6.6 20.4 9.3 C20.4 14 14.6 17.4 12 20 Z"
private const val Speaker =
    "M3.75 10 A1.25 1.25 0 0 1 5 8.75 H7.5 L11.3 5.6 A0.75 0.75 0 0 1 12.5 6.18 V17.82 A0.75 0.75 0 0 1 11.3 18.4 L7.5 15.25 H5 A1.25 1.25 0 0 1 3.75 14 Z"
private const val LoopTop = "M4.25 11.25 V9.6 A3 3 0 0 1 7.25 6.6 H19.4"
private const val LoopBottom = "M19.75 12.75 V14.4 A3 3 0 0 1 16.75 17.4 H4.6"
private const val LoopHeads = "M16.9 4.1 L19.4 6.6 L16.9 9.1 M7.1 14.9 L4.6 17.4 L7.1 19.9"

object AmIcons {
    val Home by lazy {
        icon(
            "Home",
            Part("M4 10.6 L11.04 4.42 A1.45 1.45 0 0 1 12.96 4.42 L20 10.6 V18.3 A2.2 2.2 0 0 1 17.8 20.5 H6.2 A2.2 2.2 0 0 1 4 18.3 Z"),
            Part("M9.6 20.5 V15.6 A1.2 1.2 0 0 1 10.8 14.4 H13.2 A1.2 1.2 0 0 1 14.4 15.6 V20.5"),
        )
    }
    val Browse by lazy {
        icon(
            "Browse",
            Part(box(3.75f, 3.75f, 7f, 7f, 2.2f)),
            Part(box(13.25f, 3.75f, 7f, 7f, 2.2f)),
            Part(box(3.75f, 13.25f, 7f, 7f, 2.2f)),
            Part(box(13.25f, 13.25f, 7f, 7f, 2.2f)),
        )
    }
    val Search by lazy { icon("Search", Part(circle(10.75f, 10.75f, 6.5f)), Part("M15.6 15.6 L20.25 20.25")) }
    val Heart by lazy { icon("Heart", Part(HeartShape)) }
    val HeartFilled by lazy { icon("HeartFilled", Part(HeartShape, fill = true)) }
    val Album by lazy {
        icon(
            "Album",
            Part(box(3.75f, 8.3f, 16.5f, 12.2f, 2.6f)),
            Part("M5.9 5.55 H18.1"),
            Part("M8.1 2.9 H15.9"),
        )
    }
    val Artist by lazy {
        icon(
            "Artist",
            Part(box(8.75f, 3.25f, 6.5f, 10.5f, 3.25f)),
            Part("M5.5 11 A6.5 6.5 0 0 0 18.5 11"),
            Part("M12 17.5 V20.75"),
            Part("M9 20.75 H15"),
        )
    }
    val Song by lazy {
        icon(
            "Song",
            Part("M8.75 17.25 V6 L19.25 3.75 V15.25"),
            Part(circle(6.4f, 17.25f, 2.35f), fill = true, stroke = 0f),
            Part(circle(16.9f, 15.25f, 2.35f), fill = true, stroke = 0f),
        )
    }
    val Playlist by lazy {
        icon(
            "Playlist",
            Part("M4 6.25 H15.75"),
            Part("M4 11 H15.75"),
            Part("M4 15.75 H10.5"),
            Part("M17.75 17.6 V8.6 L20.6 9.7"),
            Part(circle(15.5f, 17.6f, 2.25f), fill = true, stroke = 0f),
        )
    }
    val Download by lazy {
        icon("Download", Part(circle(12f, 12f, 8.5f)), Part("M12 7.6 V15.6"), Part("M8.6 12.4 L12 15.8 L15.4 12.4"))
    }
    val Downloaded by lazy {
        icon(
            "Downloaded",
            Part(
                circle(12f, 12f, 9.25f) + " M11.05 6.95 H12.95 V12.35 L15 10.3 L16.35 11.65 L12 16 L7.65 11.65 L9 10.3 L11.05 12.35 Z",
                fill = true,
                stroke = 0f,
                evenOdd = true,
            ),
        )
    }
    val Clock by lazy { icon("Clock", Part(circle(12f, 12f, 8.5f)), Part("M12 7.4 V12 L15.1 13.9")) }
    val Chart by lazy {
        icon(
            "Chart",
            Part("M5.5 19.25 V14.5", stroke = 2.3f),
            Part("M10 19.25 V8.5", stroke = 2.3f),
            Part("M14.5 19.25 V11.75", stroke = 2.3f),
            Part("M19 19.25 V4.75", stroke = 2.3f),
        )
    }

    val Play by lazy {
        icon(
            "Play",
            Part(
                "M8.6 5.55 C8.6 4.95 9.25 4.6 9.75 4.9 L19.3 11.15 C19.75 11.45 19.75 12.55 19.3 12.85 L9.75 19.1 C9.25 19.4 8.6 19.05 8.6 18.45 Z",
                fill = true,
                stroke = 0f,
            ),
        )
    }
    val Pause by lazy {
        icon("Pause", Part(box(6.25f, 5f, 4.25f, 14f, 1.4f), fill = true, stroke = 0f), Part(box(13.5f, 5f, 4.25f, 14f, 1.4f), fill = true, stroke = 0f))
    }
    val Next by lazy {
        icon(
            "Next",
            Part("M3.75 6.6 L11.6 12 L3.75 17.4 Z", fill = true, stroke = 1.4f),
            Part("M11.9 6.6 L19.75 12 L11.9 17.4 Z", fill = true, stroke = 1.4f),
        )
    }
    val Previous by lazy {
        icon(
            "Previous",
            Part("M20.25 6.6 L12.4 12 L20.25 17.4 Z", fill = true, stroke = 1.4f),
            Part("M12.1 6.6 L4.25 12 L12.1 17.4 Z", fill = true, stroke = 1.4f),
        )
    }
    val Shuffle by lazy {
        icon(
            "Shuffle",
            Part("M3.75 7.25 H6.6 C9.3 7.25 10.4 8.9 12 12 C13.6 15.1 14.7 16.75 17.4 16.75 H20"),
            Part("M3.75 16.75 H6.6 C8.25 16.75 9.3 16.15 10.25 14.95"),
            Part("M13.75 9.05 C14.7 7.85 15.75 7.25 17.4 7.25 H20"),
            Part("M17.6 4.6 L20.25 7.25 L17.6 9.9"),
            Part("M17.6 14.1 L20.25 16.75 L17.6 19.4"),
        )
    }
    val Repeat by lazy { icon("Repeat", Part(LoopTop), Part(LoopBottom), Part(LoopHeads)) }
    val RepeatOne by lazy {
        icon("RepeatOne", Part(LoopTop), Part(LoopBottom), Part(LoopHeads), Part("M10.9 10.4 L12.35 9.5 V14.5", stroke = 1.6f))
    }
    val Queue by lazy {
        icon(
            "Queue",
            Part(circle(5f, 6.5f, 1.35f), fill = true, stroke = 0f),
            Part(circle(5f, 12f, 1.35f), fill = true, stroke = 0f),
            Part(circle(5f, 17.5f, 1.35f), fill = true, stroke = 0f),
            Part("M9 6.5 H20"),
            Part("M9 12 H20"),
            Part("M9 17.5 H20"),
        )
    }
    val Lyrics by lazy {
        icon(
            "Lyrics",
            Part(
                "M7.25 4.25 H16.75 A3.5 3.5 0 0 1 20.25 7.75 V13 A3.5 3.5 0 0 1 16.75 16.5 H11 L7.9 19.6 " +
                    "A0.55 0.55 0 0 1 7.25 19.2 V16.5 A3.5 3.5 0 0 1 3.75 13 V7.75 A3.5 3.5 0 0 1 7.25 4.25 Z",
            ),
            Part(circle(9.4f, 11.2f, 1.3f), fill = true, stroke = 0f),
            Part("M8.1 11.2 C8.1 9.6 8.9 8.55 10.3 8.1", stroke = 1.35f),
            Part(circle(14.6f, 11.2f, 1.3f), fill = true, stroke = 0f),
            Part("M13.3 11.2 C13.3 9.6 14.1 8.55 15.5 8.1", stroke = 1.35f),
        )
    }
    val VolumeLow by lazy {
        icon("VolumeLow", Part(Speaker, fill = true, stroke = 0f), Part("M15.4 9.3 A3.8 3.8 0 0 1 15.4 14.7"))
    }
    val VolumeHigh by lazy {
        icon(
            "VolumeHigh",
            Part(Speaker, fill = true, stroke = 0f),
            Part("M15.4 9.3 A3.8 3.8 0 0 1 15.4 14.7"),
            Part("M18 6.6 A7.6 7.6 0 0 1 18 17.4"),
        )
    }
    val VolumeMute by lazy {
        icon("VolumeMute", Part(Speaker, fill = true, stroke = 0f), Part("M15.75 9.75 L20.25 14.25"), Part("M20.25 9.75 L15.75 14.25"))
    }
    val AudioOutput by lazy {
        icon(
            "AudioOutput",
            Part("M6.2 16.6 A8.2 8.2 0 1 1 17.8 16.6"),
            Part("M9.05 13.95 A4.3 4.3 0 1 1 14.95 13.95"),
            Part("M12 14.6 L15.6 19.75 H8.4 Z", fill = true, stroke = 1.3f),
        )
    }
    val Translate by lazy {
        icon(
            "Translate",
            Part(circle(12f, 12f, 8.5f)),
            Part("M3.5 12 H20.5"),
            Part("M12 3.5 C9 6.3 9 17.7 12 20.5"),
            Part("M12 3.5 C15 6.3 15 17.7 12 20.5"),
        )
    }
    val Sliders by lazy {
        icon(
            "Sliders",
            Part("M6 4 V20"),
            Part("M12 4 V20"),
            Part("M18 4 V20"),
            Part(circle(6f, 14.5f, 2.4f), fill = true, stroke = 0f),
            Part(circle(12f, 8.5f, 2.4f), fill = true, stroke = 0f),
            Part(circle(18f, 12.5f, 2.4f), fill = true, stroke = 0f),
        )
    }
    val Radio by lazy {
        icon(
            "Radio",
            Part(circle(12f, 12f, 1.75f), fill = true, stroke = 0f),
            Part("M8.35 8.35 A5.15 5.15 0 0 0 8.35 15.65"),
            Part("M15.65 8.35 A5.15 5.15 0 0 1 15.65 15.65"),
            Part("M5.6 5.6 A9.05 9.05 0 0 0 5.6 18.4"),
            Part("M18.4 5.6 A9.05 9.05 0 0 1 18.4 18.4"),
        )
    }
    val PlayNext by lazy {
        icon(
            "PlayNext",
            Part("M4 4.6 L8.6 7.25 L4 9.9 Z", fill = true, stroke = 1.2f),
            Part("M11.75 7.25 H20"),
            Part("M4 12.75 H20"),
            Part("M4 18.25 H20"),
        )
    }
    val QueueAdd by lazy {
        icon(
            "QueueAdd",
            Part("M4 5.75 H20"),
            Part("M4 11.25 H20"),
            Part("M11.75 16.75 H20"),
            Part("M4 14.1 L8.6 16.75 L4 19.4 Z", fill = true, stroke = 1.2f),
        )
    }

    val More by lazy {
        icon(
            "More",
            Part(circle(5.75f, 12f, 1.65f), fill = true, stroke = 0f),
            Part(circle(12f, 12f, 1.65f), fill = true, stroke = 0f),
            Part(circle(18.25f, 12f, 1.65f), fill = true, stroke = 0f),
        )
    }
    val Plus by lazy { icon("Plus", Part("M12 5.25 V18.75", stroke = 1.9f), Part("M5.25 12 H18.75", stroke = 1.9f)) }
    val Check by lazy { icon("Check", Part("M5 12.4 L9.6 17 L19 7.25", stroke = 1.9f)) }
    val Close by lazy { icon("Close", Part("M6.75 6.75 L17.25 17.25", stroke = 1.9f), Part("M17.25 6.75 L6.75 17.25", stroke = 1.9f)) }
    val Remove by lazy { icon("Remove", Part(circle(12f, 12f, 8.5f)), Part("M8.25 12 H15.75")) }
    val ChevronLeft by lazy { icon("ChevronLeft", Part("M14.75 5.75 L8.5 12 L14.75 18.25", stroke = 2f)) }
    val ChevronRight by lazy { icon("ChevronRight", Part("M9.25 5.75 L15.5 12 L9.25 18.25", stroke = 2f)) }
    val Sidebar by lazy {
        icon(
            "Sidebar",
            Part("M7 4.75 H17 A2.25 2.25 0 0 1 19.25 7 V17 A2.25 2.25 0 0 1 17 19.25 H7 A2.25 2.25 0 0 1 4.75 17 V7 A2.25 2.25 0 0 1 7 4.75 Z"),
            Part("M10 4.75 V19.25"),
        )
    }
    val ChevronDown by lazy { icon("ChevronDown", Part("M5.75 9.25 L12 15.5 L18.25 9.25", stroke = 2f)) }
    val Grip by lazy { icon("Grip", Part("M5 8 H19", stroke = 1.8f), Part("M5 12 H19", stroke = 1.8f), Part("M5 16 H19", stroke = 1.8f)) }

    val User by lazy {
        icon("User", Part(circle(12f, 8f, 3.75f)), Part("M4.75 20 C4.75 16.55 8.05 14.5 12 14.5 C15.95 14.5 19.25 16.55 19.25 20"))
    }
    val Settings by lazy { icon("Settings", Part(gear()), Part(circle(12f, 12f, 2.9f))) }
    val Edit by lazy {
        icon(
            "Edit",
            Part("M4.25 19.75 L5.1 15.9 L15.55 5.45 A2.05 2.05 0 0 1 18.45 5.45 L18.55 5.55 A2.05 2.05 0 0 1 18.55 8.45 L8.1 18.9 Z"),
            Part("M13.6 7.4 L16.6 10.4"),
        )
    }
    val Trash by lazy {
        icon(
            "Trash",
            Part("M4.25 6.75 H19.75"),
            Part("M9.25 6.75 V5.25 A1.5 1.5 0 0 1 10.75 3.75 H13.25 A1.5 1.5 0 0 1 14.75 5.25 V6.75"),
            Part("M6.25 6.75 L7.05 18.6 A2 2 0 0 0 9.05 20.5 H14.95 A2 2 0 0 0 16.95 18.6 L17.75 6.75"),
            Part("M10.25 10.5 V16.5"),
            Part("M13.75 10.5 V16.5"),
        )
    }
    val Copy by lazy {
        icon(
            "Copy",
            Part(box(8.25f, 8.25f, 12f, 12f, 2.4f)),
            Part("M15.75 8.25 V6 A2.25 2.25 0 0 0 13.5 3.75 H6 A2.25 2.25 0 0 0 3.75 6 V13.5 A2.25 2.25 0 0 0 6 15.75 H8.25"),
        )
    }
    val Folder by lazy {
        icon(
            "Folder",
            Part("M3.75 7.5 A2.25 2.25 0 0 1 6 5.25 H9.3 A1.6 1.6 0 0 1 10.45 5.75 L12.1 7.5 H18 A2.25 2.25 0 0 1 20.25 9.75 V16.5 A2.25 2.25 0 0 1 18 18.75 H6 A2.25 2.25 0 0 1 3.75 16.5 Z"),
        )
    }
    val SignIn by lazy {
        icon(
            "SignIn",
            Part("M13.5 4.25 H17.5 A2.25 2.25 0 0 1 19.75 6.5 V17.5 A2.25 2.25 0 0 1 17.5 19.75 H13.5"),
            Part("M4.25 12 H14.5"),
            Part("M10.75 8.25 L14.5 12 L10.75 15.75"),
        )
    }
    val SignOut by lazy {
        icon(
            "SignOut",
            Part("M10.5 4.25 H6.5 A2.25 2.25 0 0 0 4.25 6.5 V17.5 A2.25 2.25 0 0 0 6.5 19.75 H10.5"),
            Part("M9.5 12 H19.75"),
            Part("M16 8.25 L19.75 12 L16 15.75"),
        )
    }
}
