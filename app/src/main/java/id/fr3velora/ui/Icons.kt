package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun lucide(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private const val CIRCLE = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0z"

object Ic {
    val Dashboard by lazy {
        lucide(
            "dashboard",
            "M3 4a1 1 0 0 1 1-1h5a1 1 0 0 1 1 1v7a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z",
            "M14 4a1 1 0 0 1 1-1h5a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1z",
            "M14 13a1 1 0 0 1 1-1h5a1 1 0 0 1 1 1v7a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1z",
            "M3 17a1 1 0 0 1 1-1h5a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z",
        )
    }
    val Globe by lazy {
        lucide(
            "globe",
            CIRCLE,
            "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20",
            "M2 12h20",
        )
    }
    val User by lazy { lucide("user", "M20 21a8 8 0 0 0-16 0", "M12 13a4 4 0 1 0 0-8a4 4 0 0 0 0 8z") }
    val Mail by lazy { lucide("mail", "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "m22 6-10 7L2 6") }
    val Settings by lazy {
        lucide(
            "settings",
            "M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8z",
            "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06-1.5 2.6-.08-.02a1.65 1.65 0 0 0-1.78.36l-.06.06h-3l-.02-.08a1.65 1.65 0 0 0-1.28-1.19l-.08-.01-1.5-2.6.06-.06a1.65 1.65 0 0 0 .33-1.82l-.03-.07-1.5-2.6.05-.07a1.65 1.65 0 0 0 .2-1.82l-.04-.07 1.5-2.6.08.02a1.65 1.65 0 0 0 1.78-.36l.06-.06h3l.02.08a1.65 1.65 0 0 0 1.28 1.19l.08.01 1.5 2.6-.06.06a1.65 1.65 0 0 0-.33 1.82l.03.07z",
        )
    }
    val Terminal by lazy { lucide("terminal", "m4 17 6-6-6-6", "M12 19h8") }
    val Sliders by lazy {
        lucide(
            "sliders",
            "M10 5H3", "M12 19H3", "M14 3v4", "M16 17v4", "M21 12h-9", "M21 19h-5", "M21 5h-7", "M8 10v4", "M8 12H3",
        )
    }
    val Play by lazy {
        lucide("play", "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z")
    }
    val Stop by lazy {
        lucide("stop", "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z")
    }
    val Copy by lazy {
        lucide(
            "copy",
            "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2z",
            "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2",
        )
    }
    val External by lazy {
        lucide("external", "M15 3h6v6", "M10 14 21 3", "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6")
    }
    val Activity by lazy {
        lucide(
            "activity",
            "M22 12h-2.48a2 2 0 0 0-1.93 1.46l-2.35 8.36a.25.25 0 0 1-.48 0L9.24 2.18a.25.25 0 0 0-.48 0l-2.35 8.36A2 2 0 0 1 4.49 12H2",
        )
    }
    val Server by lazy {
        lucide(
            "server",
            "M4 2h16a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z",
            "M4 14h16a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2z",
            "M6 6h.01",
            "M6 18h.01",
        )
    }
    val Cloud by lazy { lucide("cloud", "M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z") }
    val Phone by lazy {
        lucide(
            "phone",
            "M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z",
            "M12 18h.01",
        )
    }
    val Folder by lazy {
        lucide(
            "folder",
            "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z",
        )
    }
    val Package by lazy {
        lucide(
            "package",
            "M11 21.73a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73z",
            "M12 22V12",
            "m3.3 7 8.7 5 8.7-5",
            "m7.5 4.27 9 5.15",
        )
    }
    val File by lazy { lucide("file", "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z", "M14 2v4a2 2 0 0 0 2 2h4") }
    val CloudUpload by lazy {
        lucide(
            "cloud-upload",
            "M12 13v8",
            "M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242",
            "m8 17 4-4 4 4",
        )
    }
    val CircleCheck by lazy { lucide("circle-check", CIRCLE, "m9 12 2 2 4-4") }
    val CircleX by lazy { lucide("circle-x", CIRCLE, "m15 9-6 6", "m9 9 6 6") }
    val Check by lazy { lucide("check", "M20 6 9 17l-5-5") }
    val Alert by lazy {
        lucide(
            "alert",
            "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3",
            "M12 9v4",
            "M12 17h.01",
        )
    }
    val Battery by lazy {
        lucide(
            "battery-warning",
            "M10 17h.01",
            "M10 7v6",
            "M14 7h2a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2h-2",
            "M22 11v2",
            "M6 7H4a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h1",
        )
    }
    val Trash by lazy {
        lucide(
            "trash",
            "M3 6h18",
            "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6",
            "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2",
        )
    }
    val Reset by lazy { lucide("rotate-ccw", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5") }
    val Refresh by lazy {
        lucide("refresh-cw", "M20 11a8.1 8.1 0 0 0-15.5-2M4 4v5h5", "M4 13a8.1 8.1 0 0 0 15.5 2M20 20v-5h-5")
    }
    val Eye by lazy {
        lucide(
            "eye",
            "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0",
            "M9 12a3 3 0 1 0 6 0 3 3 0 1 0-6 0",
        )
    }
    val EyeOff by lazy {
        lucide(
            "eye-off",
            "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49",
            "M14.084 14.158a3 3 0 0 1-4.242-4.242",
            "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
            "m2 2 20 20",
        )
    }
    val Key by lazy {
        lucide(
            "key",
            "M2.586 17.414A2 2 0 0 0 2 18.828V21a1 1 0 0 0 1 1h3a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h1a1 1 0 0 0 1-1v-1a1 1 0 0 1 1-1h.172a2 2 0 0 0 1.414-.586l.814-.814a6.5 6.5 0 1 0-4-4z",
            "M16.5 7.5h.01",
        )
    }
    val Power by lazy { lucide("power", "M12 2v10", "M18.4 6.6a9 9 0 1 1-12.77.04") }
    val Hash by lazy { lucide("hash", "M4 9h16", "M4 15h16", "M10 3 8 21", "M16 3l-2 18") }
    val ArrowDown by lazy { lucide("arrow-down", "M12 17V3", "m6 11 6 6 6-6", "M19 21H5") }
    val Zap by lazy {
        lucide(
            "zap",
            "M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z",
        )
    }
    val Plus by lazy { lucide("plus", "M5 12h14", "M12 5v14") }
    val Menu by lazy { lucide("menu", "M4 6h16", "M4 12h16", "M4 18h16") }
    val Close by lazy { lucide("x", "M18 6 6 18", "m6 6 12 12") }
    val Send by lazy { lucide("send", "m22 2-7 20-4-9-9-4Z", "M22 2 11 13") }
    val ChevronUp by lazy { lucide("chevron-up", "m18 15-6-6-6 6") }
    val ChevronDown by lazy { lucide("chevron-down", "m6 9 6 6 6-6") }
    val ChevronRight by lazy { lucide("chevron-right", "m9 18 6-6-6-6") }
    val Clipboard by lazy {
        lucide(
            "clipboard",
            "M8 2h8a1 1 0 0 1 1 1v2a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1z",
            "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2",
        )
    }
    val Wifi by lazy {
        lucide(
            "wifi",
            "M12 20h.01",
            "M2 8.82a15 15 0 0 1 20 0",
            "M5 12.859a10 10 0 0 1 14 0",
            "M8.5 16.429a5 5 0 0 1 7 0",
        )
    }
    val Gauge by lazy { lucide("gauge", "m12 14 4-4", "M3.34 19a10 10 0 1 1 17.32 0") }
    val ArrowUp by lazy { lucide("arrow-up", "m5 12 7-7 7 7", "M12 19V5") }
    val Volume by lazy {
        lucide(
            "volume-2",
            "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
            "M16 9a5 5 0 0 1 0 6",
            "M19.364 18.364a9 9 0 0 0 0-12.728",
        )
    }
    val VolumeOff by lazy {
        lucide(
            "volume-x",
            "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
            "m22 9-6 6",
            "m16 9 6 6",
        )
    }

    val Save by lazy {
        lucide(
            "save",
            "M15.2 3a2 2 0 0 1 1.4.6l3.8 3.8a2 2 0 0 1 .6 1.4V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M17 21v-7a1 1 0 0 0-1-1H8a1 1 0 0 0-1 1v7",
            "M7 3v4a1 1 0 0 0 1 1h7",
        )
    }
    val Undo by lazy { lucide("undo", "M9 14 4 9l5-5", "M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5a5.5 5.5 0 0 1-5.5 5.5H11") }
    val Redo by lazy { lucide("redo", "m15 14 5-5-5-5", "M20 9H9.5A5.5 5.5 0 0 0 4 14.5A5.5 5.5 0 0 0 9.5 20H13") }
    val Code by lazy { lucide("code", "m16 18 6-6-6-6", "m8 6-6 6 6 6") }
    val More by lazy { lucide("more", "M12 5h.01", "M12 12h.01", "M12 19h.01") }
    val Archive by lazy {
        lucide(
            "archive",
            "M4 3h16a2 2 0 0 1 2 2v1a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M4 8v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8",
            "M10 12h4",
        )
    }
    val FolderPlus by lazy {
        lucide(
            "folder-plus",
            "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z",
            "M12 10v6",
            "M9 13h6",
        )
    }
    val FilePlus by lazy {
        lucide(
            "file-plus",
            "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z",
            "M14 2v4a2 2 0 0 0 2 2h4",
            "M9 15h6",
            "M12 18v-6",
        )
    }
    val PenLine by lazy {
        lucide(
            "pen-line",
            "M12 20h9",
            "M16.376 3.622a1 1 0 0 1 3.002 3.002L7.368 18.635a2 2 0 0 1-.855.506l-2.872.838a.5.5 0 0 1-.62-.62l.838-2.872a2 2 0 0 1 .506-.854z",
        )
    }
    val ArrowRight by lazy { lucide("arrow-right", "M5 12h14", "m12 5 7 7-7 7") }
    val ArrowLeft by lazy { lucide("arrow-left", "m12 19-7-7 7-7", "M19 12H5") }
    val Scissors by lazy {
        lucide(
            "scissors",
            "M3 6a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M3 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M20 4 8.12 15.88",
            "M14.47 14.48 20 20",
            "M8.12 8.12 12 12",
        )
    }
    val Image by lazy {
        lucide(
            "image",
            "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M9 8.5a1.5 1.5 0 1 1-3 0a1.5 1.5 0 1 1 3 0z",
            "m21 15-3.09-3.09a2 2 0 0 0-2.82 0L6 21",
        )
    }
    val Film by lazy {
        lucide(
            "film",
            "M4 3h16a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z",
            "M7 3v18", "M17 3v18", "M3 12h18", "M3 7.5h4", "M3 16.5h4", "M17 7.5h4", "M17 16.5h4",
        )
    }
    val ScanFace by lazy {
        lucide(
            "scan-face",
            "M3 7V5a2 2 0 0 1 2-2h2", "M17 3h2a2 2 0 0 1 2 2v2", "M21 17v2a2 2 0 0 1-2 2h-2", "M7 21H5a2 2 0 0 1-2-2v-2",
            "M8 14s1.5 2 4 2 4-2 4-2", "M9 9h.01", "M15 9h.01",
        )
    }
    val Lock by lazy {
        lucide(
            "lock",
            "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z",
            "M7 11V7a5 5 0 0 1 10 0v4",
        )
    }
    val Download by lazy {
        lucide(
            "download",
            "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
            "M7 10l5 5 5-5",
            "M12 15V3",
        )
    }
    val Edit by lazy {
        lucide(
            "pencil",
            "M12 20h9",
            "M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z",
        )
    }
    val Hammer by lazy {
        lucide(
            "hammer",
            "m15 12-8.5 8.5c-.83.83-2.17.83-3 0 0 0 0 0 0 0a2.12 2.12 0 0 1 0-3L12 9",
            "M17.64 15 22 10.64",
            "m20.91 11.7-1.25-1.25c-.1-.1-.31-.29-.62-.16a6.42 6.42 0 0 1-2.8-.27 6.4 6.4 0 0 1-2.1-1.46 6.4 6.4 0 0 1-1.46-2.1 6.42 6.42 0 0 1-.27-2.8c.13-.31-.06-.52-.16-.62L11.1 1.1",
        )
    }
    val Spark by lazy {
        lucide(
            "sparkles",
            "M9.94 14.68c.1.6.56 1.06 1.16 1.16l2.9.5-2.9.5c-.6.1-1.06.56-1.16 1.16l-.5 2.9-.5-2.9c-.1-.6-.56-1.06-1.16-1.16l-2.9-.5 2.9-.5c.6-.1 1.06-.56 1.16-1.16l.5-2.9z",
            "M18 2v4",
            "M20 4h-4",
            "M4 14v4",
            "M6 16H2",
        )
    }
    val Fingerprint by lazy {
        lucide(
            "fingerprint",
            "M12 10a2 2 0 0 0-2 2c0 1.02-.1 2.51-.26 4",
            "M14 13.12c0 2.38 0 6.38-1 8.88",
            "M17.29 21.02c.12-.6.43-2.3.5-3.02",
            "M2 12a10 10 0 0 1 18-6",
            "M2 16h.01",
            "M21.8 16c.2-2 .131-5.354 0-6",
            "M5 19.5C5.5 18 6 15 6 12a6 6 0 0 1 .34-2",
            "M8.65 22c.21-.66.45-1.32.57-2",
            "M9 6.8a6 6 0 0 1 9 5.2v2",
        )
    }
    val Grid by lazy { lucide("grid", "M3 3h18v18H3z", "M3 9h18", "M3 15h18", "M9 3v18", "M15 3v18") }
    val Search by lazy { lucide("search", "M3 11a8 8 0 1 0 16 0a8 8 0 1 0-16 0", "m21 21-4.3-4.3") }
    val Sort by lazy { lucide("arrow-up-down", "m21 16-4 4-4-4", "M17 20V4", "m3 8 4-4 4 4", "M7 4v16") }
}


internal object ProfileSvg {
    val User by lazy { lucide("profile-user", "M12 12.1a3.4 3.4 0 1 0 0-6.8a3.4 3.4 0 0 0 0 6.8Z", "M4.5 20.3c.6-3.7 3.3-5.7 7.5-5.7s6.9 2 7.5 5.7", "M18.3 4.5l.6 1.4 1.6.6-1.6.6-.6 1.6-.6-1.6-1.5-.6 1.5-.6z") }
    val Mail by lazy { lucide("profile-mail", "M4.2 6.5h15.6A1.7 1.7 0 0 1 21.5 8.2v9.3a1.7 1.7 0 0 1-1.7 1.7H4.2a1.7 1.7 0 0 1-1.7-1.7V8.2a1.7 1.7 0 0 1 1.7-1.7Z", "m4.5 8 7.5 5.7L19.5 8", "M17 17h2.5") }
    val Key by lazy { lucide("profile-key", "M15.5 14.3a5.3 5.3 0 1 1 .2-7.5a5.3 5.3 0 0 1-.2 7.5Z", "M15.4 7.2 21 1.8", "m17.7 5 2.2 2.2", "m19.3 3.4 1.8 1.8", "M10.3 10.5h.01") }
    val Settings by lazy { lucide("profile-settings", "M12 8.4a3.6 3.6 0 1 0 0 7.2a3.6 3.6 0 0 0 0-7.2z", "M19.4 13.6a7.6 7.6 0 0 0 0-3.2l1.7-1.3-1.6-2.8-2 .7a7.6 7.6 0 0 0-2.8-1.6L14.4 3h-4.8l-.3 2.4A7.6 7.6 0 0 0 6.5 7l-2-.7-1.6 2.8 1.7 1.3a7.6 7.6 0 0 0 0 3.2l-1.7 1.3 1.6 2.8 2-.7a7.6 7.6 0 0 0 2.8 1.6l.3 2.4h4.8l.3-2.4a7.6 7.6 0 0 0 2.8-1.6l2 .7 1.6-2.8z") }
    val Cloud by lazy { lucide("profile-cloud", "M7 18.5h9.8a4.4 4.4 0 0 0 .4-8.8 5.6 5.6 0 0 0-10.7-.1A4.5 4.5 0 0 0 7 18.5Z", "M8.3 13.4h.01", "M11.2 13.4h.01", "M14.1 13.4h.01") }
    val CloudUpload by lazy { lucide("profile-cloud-upload", "M7 17.3h9.8a4.2 4.2 0 0 0 .3-8.4 5.7 5.7 0 0 0-10.8 0A4.3 4.3 0 0 0 7 17.3Z", "M12 21v-7.5", "m9.2 16.3 2.8-2.8 2.8 2.8", "M18.4 5.4l.4 1 .9.4-.9.4-.4.9-.4-.9-.9-.4.9-.4z") }
    val Alert by lazy { lucide("profile-alert", "M12 3.2 20 6v5.2c0 4.6-3.5 7.9-8 9.8-4.5-1.9-8-5.2-8-9.8V6z", "M12 8.2v4.7", "M12 16.2h.01") }
    val Check by lazy { lucide("profile-check", "M12 2.8 14.4 4l2.7-.2 1.1 2.4 2.4 1.1-.2 2.7 1.2 2-1.7 2.1-.2 2.7-2.6.8-1.7 2-2.6-.8-2.6.8-1.7-2-2.6-.8-.2-2.7-1.7-2.1 1.2-2-.2-2.7 2.4-1.1 1.1-2.4 2.7.2z", "m8.1 12.2 2.5 2.5 5.3-5.4") }
    val Star by lazy { lucide("profile-star", "m12 3.5 2.5 5.1 5.6.8-4 3.9.9 5.6-5-2.7-5 2.7.9-5.6-4-3.9 5.6-.8z", "M19.2 3.2v2.4", "M18 4.4h2.4") }
    val Calendar by lazy { lucide("profile-calendar", "M5 5.5h14A1.5 1.5 0 0 1 20.5 7v12A1.5 1.5 0 0 1 19 20.5H5A1.5 1.5 0 0 1 3.5 19V7A1.5 1.5 0 0 1 5 5.5Z", "M8 3.5v4", "M16 3.5v4", "M3.5 9.5h17", "M8 13h.01", "M12 13h.01", "M16 13h.01", "M8 16.5h.01", "M12 16.5h.01") }
    val Link by lazy { lucide("profile-link", "M9.2 14.8 7.4 16.6a3.8 3.8 0 0 1-5.4-5.4l3-3a3.8 3.8 0 0 1 5.4 0", "M14.8 9.2l1.8-1.8a3.8 3.8 0 0 1 5.4 5.4l-3 3a3.8 3.8 0 0 1-5.4 0", "m8.8 15.2 6.4-6.4", "M10.5 12h3") }
}
