package com.recallai.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Recall's own icon set: 24×24 grid, 1.9 px rounded strokes, slightly soft geometry.
 * Drawn from scratch so the whole app shares one consistent visual language.
 */
object RecallIcons {
    private fun icon(name: String, vararg paths: String, filled: Set<Int> = emptySet()): ImageVector {
        val b = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        paths.forEachIndexed { i, d ->
            if (i in filled) {
                b.addPath(pathData = addPathNodes(d), fill = SolidColor(Color.Black))
            } else {
                b.addPath(
                    pathData = addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }
        return b.build()
    }

    val Home = icon("home", "M4 10.5 12 4l8 6.5V19a1.5 1.5 0 0 1-1.5 1.5H15v-5.5H9v5.5H5.5A1.5 1.5 0 0 1 4 19z")
    val Library = icon("library", "M5 4.5h3.5v15H5z", "M10.5 4.5H14v15h-3.5z", "M16 6.2l3.2-.9 3 13.6-3.3.8z")
    val Progress = icon("progress", "M4 20h16", "M6.5 16.5v-4", "M11 16.5V8.5", "M15.5 16.5v-6", "M20 16.5V5.5")
    val Settings = icon(
        "settings",
        "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z",
        "M19.4 13.5a7.7 7.7 0 0 0 0-3l2-1.5-2-3.4-2.3.9a7.6 7.6 0 0 0-2.6-1.5L14 2.5h-4l-.5 2.5a7.6 7.6 0 0 0-2.6 1.5l-2.3-.9-2 3.4 2 1.5a7.7 7.7 0 0 0 0 3l-2 1.5 2 3.4 2.3-.9a7.6 7.6 0 0 0 2.6 1.5l.5 2.5h4l.5-2.5a7.6 7.6 0 0 0 2.6-1.5l2.3.9 2-3.4z",
    )
    val Quiz = icon("quiz", "M5 4.5h14a1.5 1.5 0 0 1 1.5 1.5v12a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 18V6A1.5 1.5 0 0 1 5 4.5z", "M7 9.5l1.5 1.5L11 8.5", "M13.5 10h4", "M7 15h3.5", "M13.5 15h4")
    val Cards = icon("cards", "M8 7.5h10.5A1.5 1.5 0 0 1 20 9v9.5a1.5 1.5 0 0 1-1.5 1.5H8a1.5 1.5 0 0 1-1.5-1.5V9A1.5 1.5 0 0 1 8 7.5z", "M4 15.5V5.5A1.5 1.5 0 0 1 5.5 4H15")
    val Teacher = icon("teacher", "M4.5 5h15A1.5 1.5 0 0 1 21 6.5v9a1.5 1.5 0 0 1-1.5 1.5H11l-4.5 3.5V17h-2A1.5 1.5 0 0 1 3 15.5v-9A1.5 1.5 0 0 1 4.5 5z", "M8 10h8", "M8 13h5")
    val Panic = icon("panic", "M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16z", "M12 9v4.5l2.5 1.5", "M10 2.5h4", "M19 5.5l1.5-1.5")
    val Mic = icon("mic", "M12 3.5a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3z", "M5.5 11a6.5 6.5 0 0 0 13 0", "M12 17.5V21")
    val MicOff = icon("mic_off", "M15 10V6.5a3 3 0 0 0-5.6-1.5", "M9 9v2.5a3 3 0 0 0 4.5 2.6", "M5.5 11a6.5 6.5 0 0 0 10.4 5.2", "M18.5 11c0 .7-.1 1.3-.3 1.9", "M12 17.5V21", "M3.5 3.5l17 17")
    val Video = icon("video", "M4.5 6.5h10A1.5 1.5 0 0 1 16 8v8a1.5 1.5 0 0 1-1.5 1.5h-10A1.5 1.5 0 0 1 3 16V8a1.5 1.5 0 0 1 1.5-1.5z", "M16 10.5l5-3v9l-5-3")
    val Send = icon("send", "M4 12l16-7.5-5 16-3.5-6.5z", "M11.5 14l3.5-3.5")
    val Back = icon("back", "M15 5l-7 7 7 7")
    val Close = icon("close", "M6 6l12 12", "M18 6L6 18")
    val Check = icon("check", "M5 12.5l4.5 4.5L19 7.5")
    val Cross = icon("cross", "M7 7l10 10", "M17 7L7 17")
    val Search = icon("search", "M10.5 17.5a7 7 0 1 0 0-14 7 7 0 0 0 0 14z", "M15.5 15.5L20.5 20.5")
    val Plus = icon("plus", "M12 5v14", "M5 12h14")
    val Edit = icon("edit", "M4.5 19.5l1-4.5L15.5 5a2.1 2.1 0 0 1 3 3l-10 10z", "M13.5 7l3 3")
    val Trash = icon("trash", "M4.5 7h15", "M9.5 7V4.5h5V7", "M6.5 7l1 12.5h9l1-12.5", "M10 11v5", "M14 11v5")
    val Retry = icon("retry", "M4.5 12a7.5 7.5 0 1 0 2.2-5.3", "M4.5 4.5v4h4")
    val Sparkle = icon("sparkle", "M12 3.5l1.8 5 5 1.8-5 1.8-1.8 5-1.8-5-5-1.8 5-1.8z", "M18.5 15.5l.7 1.8 1.8.7-1.8.7-.7 1.8-.7-1.8-1.8-.7 1.8-.7z")
    val Flag = icon("flag", "M5.5 21V4", "M5.5 4.5h11l-2 4 2 4h-11")
    val Attach = icon("attach", "M19 11.5l-7.2 7.2a4.5 4.5 0 0 1-6.4-6.4l7.8-7.8a3 3 0 0 1 4.2 4.2l-7.6 7.6a1.5 1.5 0 0 1-2.1-2.1l7-7")
    val Camera = icon("camera", "M4.5 7.5h3l1.5-2.5h6l1.5 2.5h3A1.5 1.5 0 0 1 21 9v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18V9a1.5 1.5 0 0 1 1.5-1.5z", "M12 16.5a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z")
    val Document = icon("document", "M6.5 3.5h7.5l4.5 4.5v11a1.5 1.5 0 0 1-1.5 1.5h-10.5A1.5 1.5 0 0 1 5 19V5a1.5 1.5 0 0 1 1.5-1.5z", "M13.5 3.5V8.5h5", "M8.5 13h7", "M8.5 16.5h5")
    val Lock = icon("lock", "M6.5 10.5h11A1.5 1.5 0 0 1 19 12v7a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 19v-7a1.5 1.5 0 0 1 1.5-1.5z", "M8 10.5V7.5a4 4 0 0 1 8 0v3")
    val Shield = icon("shield", "M12 3l7.5 3v5.5c0 4.5-3.2 8-7.5 9.5-4.3-1.5-7.5-5-7.5-9.5V6z", "M9 12l2 2 4-4")
    val Speaker = icon("speaker", "M4 9.5h3.5L12 5.5v13l-4.5-4H4z", "M15.5 9a4 4 0 0 1 0 6", "M18 6.5a7.5 7.5 0 0 1 0 11")
    val Stop = icon("stop", "M7 7h10v10H7z")
    val More = icon("more", "M12 6.5h.01", "M12 12h.01", "M12 17.5h.01")
    val Flame = icon("flame", "M12 21c3.6 0 6-2.5 6-6 0-4-3-6-4-10-2 1.5-3 3.5-3 5.5-1-.5-2-1.5-2.3-3C7 9 6 11.2 6 15c0 3.5 2.4 6 6 6z")
    val Bulb = icon("bulb", "M9 17.5h6", "M10 21h4", "M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2V16h5v-.1c0-.8.4-1.5 1-2A6 6 0 0 0 12 3z")
    val Chevron = icon("chevron", "M9.5 5.5l6.5 6.5-6.5 6.5")
    val Clock = icon("clock", "M12 20.5a8.5 8.5 0 1 0 0-17 8.5 8.5 0 0 0 0 17z", "M12 7.5V12l3 2")
    val Target = icon("target", "M12 20.5a8.5 8.5 0 1 0 0-17 8.5 8.5 0 0 0 0 17z", "M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8z", "M12 12.01V12")
    val Star = icon("star", "M12 3.5l2.6 5.3 5.9.9-4.3 4.1 1 5.8L12 16.8l-5.2 2.8 1-5.8-4.3-4.1 5.9-.9z")
}
