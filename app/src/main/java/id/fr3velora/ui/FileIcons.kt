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

object FileIcons {
    private class P(val d: String, val fill: Long? = null, val stroke: Long? = null, val w: Float = 1.8f)

    private val cache = HashMap<String, ImageVector>()

    fun forName(fileName: String): ImageVector = of(keyOf(fileName))

    fun accentForName(fileName: String): Color = KEY_ACCENTS[keyOf(fileName)] ?: Color(0xFF7E8AA3)

    fun assetKey(fileName: String): String = keyOf(fileName)

    private fun keyOf(fileName: String): String {
        val n = fileName.lowercase()
        BY_NAME[n]?.let { return it }
        if (n.startsWith(".env")) return "env"
        return BY_EXT[n.substringAfterLast('.', "")] ?: "file"
    }

    @Synchronized
    private fun of(key: String): ImageVector = cache.getOrPut(key) {
        val parts = ICONS[key] ?: ICONS.getValue("file")
        ImageVector.Builder(
            name = "file_$key",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            for (p in parts) {
                addPath(
                    pathData = PathParser().parsePathString(p.d).toNodes(),
                    fill = p.fill?.let { SolidColor(Color(it)) },
                    stroke = p.stroke?.let { SolidColor(Color(it)) },
                    strokeLineWidth = if (p.stroke != null) p.w else 0f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }

    private val BY_NAME = mapOf(
        "package.json" to "npm",
        "package-lock.json" to "npm",
        "composer.json" to "php",
        "tsconfig.json" to "ts",
        "requirements.txt" to "py",
        "dockerfile" to "docker",
        ".gitignore" to "git",
        ".gitattributes" to "git",
    )

    private val BY_EXT: Map<String, String> = buildMap {
        fun e(key: String, vararg exts: String) = exts.forEach { put(it, key) }
        e("ts", "ts")
        e("react", "tsx", "jsx")
        e("js", "js", "mjs", "cjs")
        e("json", "json")
        e("php", "php")
        e("py", "py")
        e("java", "java")
        e("kt", "kt", "kts")
        e("go", "go")
        e("rs", "rs")
        e("rb", "rb")
        e("c", "c", "cpp", "cc", "h", "hpp")
        e("cs", "cs")
        e("html", "html", "htm")
        e("css", "css", "scss", "sass")
        e("vue", "vue")
        e("ejs", "ejs", "hbs", "pug", "twig")
        e("md", "md", "markdown")
        e("txt", "txt")
        e("sh", "sh", "bash", "zsh")
        e("sql", "sql", "sqlite", "db")
        e("yml", "yml", "yaml")
        e("cfg", "toml", "ini", "conf", "cfg")
        e("xml", "xml")
        e("img", "png", "jpg", "jpeg", "gif", "webp", "ico", "avif", "svg")
        e("zip", "zip", "tar", "gz", "tgz", "rar", "7z")
        e("lock", "lock")
        e("log", "log")
        e("env", "env")
        e("pdf", "pdf")
    }

    private val KEY_ACCENTS = mapOf(
        "ts" to Color(0xFF3178C6), "js" to Color(0xFFF7DF1E), "java" to Color(0xFFF0803C),
        "php" to Color(0xFF777BB4), "py" to Color(0xFF4B8BBE), "kt" to Color(0xFF7F52FF),
        "html" to Color(0xFFE34F26), "css" to Color(0xFF1572B6), "json" to Color(0xFFF5A623),
        "md" to Color(0xFF98A2B6), "sh" to Color(0xFF5FD068), "sql" to Color(0xFF4DB6D6),
        "yml" to Color(0xFFE0707A), "cfg" to Color(0xFF98A2B6), "img" to Color(0xFFE879B0),
        "zip" to Color(0xFFB28C5E), "lock" to Color(0xFF7E8AA3), "env" to Color(0xFFF5D24A),
        "npm" to Color(0xFFCB3837), "docker" to Color(0xFF4FA8F0), "git" to Color(0xFFF05033),
        "vue" to Color(0xFF42B883), "react" to Color(0xFF61DAFB), "go" to Color(0xFF00ADD8),
        "rs" to Color(0xFFDEA584), "rb" to Color(0xFFE0554F), "c" to Color(0xFF6A9FD8),
        "cs" to Color(0xFF8FD16A), "ejs" to Color(0xFFB4CA65), "xml" to Color(0xFFF0A04B),
        "txt" to Color(0xFF98A2B6), "log" to Color(0xFF7E8AA3), "pdf" to Color(0xFFF0564E),
        "file" to Color(0xFF7E8AA3),
    )

    private val ICONS: Map<String, List<P>> = mapOf(
        "ts" to listOf(
            P("""M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z""", fill = 0xFF3178C6L),
            P("""M6 11h6.5M9.25 11v7.5""", stroke = 0xFFFFFFFFL, w = 1.7f),
            P("""M19.2 11.6c-.5-.5-1.3-.8-2.1-.8-1.2 0-2 .6-2 1.5 0 2 4.4 1.1 4.4 3.5 0 1-.9 1.8-2.3 1.8-1 0-1.9-.4-2.4-1.1""", stroke = 0xFFFFFFFFL, w = 1.7f),
        ),
        "js" to listOf(
            P("""M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z""", fill = 0xFFF7DF1EL),
            P("""M11 10.8v5.3c0 1.3-.7 2.2-2.1 2.2-.9 0-1.5-.4-1.9-1.1""", stroke = 0xFF1A1A1AL, w = 1.7f),
            P("""M19.2 11.6c-.5-.5-1.3-.8-2.1-.8-1.2 0-2 .6-2 1.5 0 2 4.4 1.1 4.4 3.5 0 1-.9 1.8-2.3 1.8-1 0-1.9-.4-2.4-1.1""", stroke = 0xFF1A1A1AL, w = 1.7f),
        ),
        "java" to listOf(
            P("""M5 11h11v4.5a4 4 0 0 1-4 4H9a4 4 0 0 1-4-4z""", stroke = 0xFFF0803CL, w = 1.7f),
            P("""M16 12.5h1.2a2.3 2.3 0 0 1 0 4.6H15.5""", stroke = 0xFFF0803CL, w = 1.7f),
            P("""M4 21.5h14""", stroke = 0xFFF0803CL, w = 1.7f),
            P("""M8.5 3.5c1.3 1.2-1.3 2.3 0 3.8M12.5 3.5c1.3 1.2-1.3 2.3 0 3.8""", stroke = 0xFFE04A3AL, w = 1.7f),
        ),
        "php" to listOf(
            P("""M12 5.5c5.5 0 10 2.9 10 6.5s-4.5 6.5-10 6.5S2 15.6 2 12 6.5 5.5 12 5.5z""", fill = 0xFF777BB4L),
            P("""M4.2 15V9.5h1.9a1.7 1.7 0 0 1 0 3.4H4.2""", stroke = 0xFFFFFFFFL, w = 1.4f),
            P("""M9.8 8.5v6M9.8 12a1.6 1.6 0 0 1 3.2 0v2.5""", stroke = 0xFFFFFFFFL, w = 1.4f),
            P("""M15 15V9.5h1.9a1.7 1.7 0 0 1 0 3.4H15""", stroke = 0xFFFFFFFFL, w = 1.4f),
        ),
        "py" to listOf(
            P("""M12 2.5c-4 0-3.8 1.7-3.8 1.7v2.2h3.9v.7H6.6S3 6.8 3 12s2.6 5 2.6 5H7v-2.4s-.1-2.6 2.5-2.6h3.9s2.4.1 2.4-2.3V5.2S16.2 2.5 12 2.5z""", fill = 0xFF4B8BBEL),
            P("""M12 21.5c4 0 3.8-1.7 3.8-1.7v-2.2h-3.9v-.7h5.5s3.6.3 3.6-4.9-2.6-5-2.6-5H17v2.4s.1 2.6-2.5 2.6h-3.9s-2.4-.1-2.4 2.3v3.2s-.2 2.9 3.8 2.9z""", fill = 0xFFFFD43BL),
            P("""M9.2 4a.8.8 0 1 1 0 1.6.8.8 0 0 1 0-1.6z""", fill = 0xFFFFFFFFL),
            P("""M14.8 18.4a.8.8 0 1 1 0 1.6.8.8 0 0 1 0-1.6z""", fill = 0xFF3B3B3BL),
        ),
        "kt" to listOf(
            P("""M3 3h18L12 12l9 9H3z""", fill = 0xFF7F52FFL),
        ),
        "html" to listOf(
            P("""M4 3l1.6 17.5L12 22l6.4-1.5L20 3z""", fill = 0xFFE34F26L),
            P("""M8 8h8M8.4 12h7.2l-.4 4-3.2 1-3.2-1""", stroke = 0xFFFFFFFFL, w = 1.6f),
        ),
        "css" to listOf(
            P("""M4 3l1.6 17.5L12 22l6.4-1.5L20 3z""", fill = 0xFF1572B6L),
            P("""M16 8H8.2l.4 4H15l-.4 4-2.6 1-2.6-1""", stroke = 0xFFFFFFFFL, w = 1.6f),
        ),
        "json" to listOf(
            P("""M9 3.5C7 3.5 6.5 4.5 6.5 6v2c0 1.5-1 2.5-2.5 4 1.5 1.5 2.5 2.5 2.5 4v2c0 1.5.5 2.5 2.5 2.5""", stroke = 0xFFF5A623L),
            P("""M15 3.5c2 0 2.5 1 2.5 2.5v2c0 1.5 1 2.5 2.5 4-1.5 1.5-2.5 2.5-2.5 4v2c0 1.5-.5 2.5-2.5 2.5""", stroke = 0xFFF5A623L),
        ),
        "md" to listOf(
            P("""M3 6h18v12H3z""", stroke = 0xFF98A2B6L),
            P("""M6.5 15V9l2.5 3 2.5-3v6M16.5 9v6M14.5 13l2 2 2-2""", stroke = 0xFF98A2B6L, w = 1.6f),
        ),
        "sh" to listOf(
            P("""M3 5h18v14H3z""", stroke = 0xFF5FD068L),
            P("""M7 10l3 2.5L7 15M12 15h5""", stroke = 0xFF5FD068L),
        ),
        "sql" to listOf(
            P("""M3 5c0-1.1 4-2 9-2s9 .9 9 2-4 2-9 2-9-.9-9-2z""", stroke = 0xFF4DB6D6L),
            P("""M3 5v14c0 1.1 4 2 9 2s9-.9 9-2V5M3 12c0 1.1 4 2 9 2s9-.9 9-2""", stroke = 0xFF4DB6D6L),
        ),
        "yml" to listOf(
            P("""M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1""", stroke = 0xFFE0707AL),
            P("""M15 4v4M9 10v4M17 16v4""", stroke = 0xFFE0707AL),
        ),
        "cfg" to listOf(
            P("""M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1""", stroke = 0xFF98A2B6L),
            P("""M15 4v4M9 10v4M17 16v4""", stroke = 0xFF98A2B6L),
        ),
        "img" to listOf(
            P("""M4 5h16v14H4z""", stroke = 0xFFE879B0L),
            P("""M4 16l5-5 4 4 3-3 4 4""", stroke = 0xFFE879B0L),
            P("""M15.5 8.5a1 1 0 1 1 0 .01""", stroke = 0xFFE879B0L),
        ),
        "zip" to listOf(
            P("""M3 7h18v13H3zM2 3h20v4H2zM10 12h4""", stroke = 0xFFB28C5EL),
        ),
        "lock" to listOf(
            P("""M5 11h14v10H5z""", stroke = 0xFF5F6B81L),
            P("""M8 11V7a4 4 0 0 1 8 0v4""", stroke = 0xFF5F6B81L),
        ),
        "env" to listOf(
            P("""M7.5 21a5.5 5.5 0 1 1 0-11 5.5 5.5 0 0 1 0 11z""", stroke = 0xFFF5D24AL),
            P("""M11.4 11.6 21 2M15.5 7.5l3 3L22 7l-3-3""", stroke = 0xFFF5D24AL),
        ),
        "npm" to listOf(
            P("""M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z""", fill = 0xFFCB3837L),
            P("""M6 6h12v12h-3.2V9.2h-3V18H6z""", fill = 0xFFFFFFFFL),
        ),
        "docker" to listOf(
            P("""M2 12h19c0 4-3 7-9 7S2 16 2 12z""", stroke = 0xFF4FA8F0L),
            P("""M5 8h3v3H5zM9 8h3v3H9zM13 8h3v3h-3zM9 4h3v3H9z""", stroke = 0xFF4FA8F0L, w = 1.6f),
        ),
        "git" to listOf(
            P("""M12 2l10 10-10 10L2 12z""", fill = 0xFFF05033L),
            P("""M9.5 8.4v7.2M9.5 13.2c0-1.4 1.6-2.1 3.1-1.9""", stroke = 0xFFFFFFFFL, w = 1.6f),
            P("""M9.5 7.6a.9.9 0 1 1 0 1.8.9.9 0 0 1 0-1.8zM9.5 14.6a.9.9 0 1 1 0 1.8.9.9 0 0 1 0-1.8zM15 11.1a.9.9 0 1 1 0 1.8.9.9 0 0 1 0-1.8z""", fill = 0xFFFFFFFFL),
        ),
        "vue" to listOf(
            P("""M2 4h4l6 10 6-10h4L12 22z""", fill = 0xFF42B883L),
            P("""M6 4l6 10 6-10h-3l-3 5-3-5z""", fill = 0xFF35495EL),
        ),
        "react" to listOf(
            P("""M2 12a10 4 0 1 0 20 0a10 4 0 1 0-20 0z""", stroke = 0xFF61DAFBL, w = 1.4f),
            P("""M7 3.34A10 4 60 1 0 17 20.66 10 4 60 1 0 7 3.34z""", stroke = 0xFF61DAFBL, w = 1.4f),
            P("""M17 3.34A10 4 120 1 0 7 20.66 10 4 120 1 0 17 3.34z""", stroke = 0xFF61DAFBL, w = 1.4f),
            P("""M12 10.6a1.4 1.4 0 1 1 0 2.8 1.4 1.4 0 0 1 0-2.8z""", fill = 0xFF61DAFBL),
        ),
        "go" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFF00ADD8L),
            P("""M14 2v5h5""", stroke = 0xFF00ADD8L),
            P("""M10.5 12.5 8.5 14.5l2 2""", stroke = 0xFF00ADD8L),
            P("""M13.5 12.5l2 2-2 2""", stroke = 0xFF00ADD8L),
        ),
        "rs" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFFDEA584L),
            P("""M14 2v5h5""", stroke = 0xFFDEA584L),
            P("""M10.5 12.5 8.5 14.5l2 2""", stroke = 0xFFDEA584L),
            P("""M13.5 12.5l2 2-2 2""", stroke = 0xFFDEA584L),
        ),
        "rb" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFFE0554FL),
            P("""M14 2v5h5""", stroke = 0xFFE0554FL),
            P("""M10.5 12.5 8.5 14.5l2 2""", stroke = 0xFFE0554FL),
            P("""M13.5 12.5l2 2-2 2""", stroke = 0xFFE0554FL),
        ),
        "c" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFF6A9FD8L),
            P("""M14 2v5h5""", stroke = 0xFF6A9FD8L),
            P("""M10.5 12.5 8.5 14.5l2 2""", stroke = 0xFF6A9FD8L),
            P("""M13.5 12.5l2 2-2 2""", stroke = 0xFF6A9FD8L),
        ),
        "cs" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFF8FD16AL),
            P("""M14 2v5h5""", stroke = 0xFF8FD16AL),
            P("""M10.5 12.5 8.5 14.5l2 2""", stroke = 0xFF8FD16AL),
            P("""M13.5 12.5l2 2-2 2""", stroke = 0xFF8FD16AL),
        ),
        "ejs" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFFB4CA65L),
            P("""M14 2v5h5""", stroke = 0xFFB4CA65L),
            P("""M10.5 12.5 8.5 14.5l2 2""", stroke = 0xFFB4CA65L),
            P("""M13.5 12.5l2 2-2 2""", stroke = 0xFFB4CA65L),
        ),
        "xml" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFFF0A04BL),
            P("""M14 2v5h5""", stroke = 0xFFF0A04BL),
            P("""M10.5 12.5 8.5 14.5l2 2""", stroke = 0xFFF0A04BL),
            P("""M13.5 12.5l2 2-2 2""", stroke = 0xFFF0A04BL),
        ),
        "txt" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFF98A2B6L),
            P("""M14 2v5h5""", stroke = 0xFF98A2B6L),
            P("""M9 12h6""", stroke = 0xFF98A2B6L),
            P("""M9 16h6""", stroke = 0xFF98A2B6L),
        ),
        "log" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFF5F6B81L),
            P("""M14 2v5h5""", stroke = 0xFF5F6B81L),
            P("""M9 12h6""", stroke = 0xFF5F6B81L),
            P("""M9 16h6""", stroke = 0xFF5F6B81L),
        ),
        "pdf" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFFF0564EL),
            P("""M14 2v5h5""", stroke = 0xFFF0564EL),
            P("""M9 12h6""", stroke = 0xFFF0564EL),
            P("""M9 16h6""", stroke = 0xFFF0564EL),
        ),
        "file" to listOf(
            P("""M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z""", stroke = 0xFF5F6B81L),
            P("""M14 2v5h5""", stroke = 0xFF5F6B81L),
        ),
    )
}
