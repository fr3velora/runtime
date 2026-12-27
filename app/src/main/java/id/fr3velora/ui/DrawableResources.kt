package id.fr3velora
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal object DrawableResources {


    private val systemIcons = emptyMap<String, Int>()

    private val fileTypeIcons = mapOf(
        "c" to R.drawable.filetype_c,
        "cfg" to R.drawable.filetype_cfg,
        "cs" to R.drawable.filetype_cs,
        "css" to R.drawable.filetype_css,
        "docker" to R.drawable.filetype_docker,
        "ejs" to R.drawable.filetype_ejs,
        "env" to R.drawable.filetype_env,
        "file" to R.drawable.filetype_file,
        "git" to R.drawable.filetype_git,
        "go" to R.drawable.filetype_go,
        "html" to R.drawable.filetype_html,
        "img" to R.drawable.filetype_img,
        "java" to R.drawable.filetype_java,
        "js" to R.drawable.filetype_js,
        "json" to R.drawable.filetype_json,
        "kt" to R.drawable.filetype_kt,
        "lock" to R.drawable.filetype_lock,
        "log" to R.drawable.filetype_log,
        "md" to R.drawable.filetype_md,
        "npm" to R.drawable.filetype_npm,
        "pdf" to R.drawable.filetype_pdf,
        "php" to R.drawable.filetype_php,
        "py" to R.drawable.filetype_py,
        "rb" to R.drawable.filetype_rb,
        "react" to R.drawable.filetype_react,
        "rs" to R.drawable.filetype_rs,
        "sh" to R.drawable.filetype_sh,
        "sql" to R.drawable.filetype_sql,
        "ts" to R.drawable.filetype_ts,
        "txt" to R.drawable.filetype_txt,
        "vue" to R.drawable.filetype_vue,
        "xml" to R.drawable.filetype_xml,
        "yml" to R.drawable.filetype_yml,
        "zip" to R.drawable.filetype_zip,
    )

    fun systemIcon(name: String): Int? = systemIcons[name]

    fun fileTypeIcon(key: String): Int = fileTypeIcons[key] ?: R.drawable.filetype_file
}
