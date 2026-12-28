package id.fr3velora
import androidx.compose.ui.graphics.RectangleShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay

@Composable
internal fun CodeEditor(p: FilePreview, onClose: () -> Unit, onSave: (String, Boolean, (String?) -> Unit) -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ext = p.name.substringAfterLast('.', "").lowercase()
    val original = p.text.orEmpty()

    var value by remember(p.path) { mutableStateOf(TextFieldValue(original)) }
    val undo = remember(p.path) { mutableStateListOf<TextFieldValue>() }
    val redo = remember(p.path) { mutableStateListOf<TextFieldValue>() }
    var lastPush by remember(p.path) { mutableLongStateOf(0L) }
    var saving by remember { mutableStateOf(false) }
    var autosaveStatus by remember(p.path) { mutableStateOf<String?>(null) }
    var confirmClose by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val dirty = !p.binary && value.text != original
    val canEdit = p.editable
    val latestValue by rememberUpdatedState(value)
    val latestOriginal by rememberUpdatedState(original)
    val latestSaving by rememberUpdatedState(saving)
    val latestOnSave by rememberUpdatedState(onSave)

    val change: (TextFieldValue) -> Unit = { nv ->
        if (nv.text != value.text) {
            val now = System.currentTimeMillis()
            if (undo.isEmpty() || now - lastPush > 800) {
                undo.add(value)
                if (undo.size > 100) undo.removeAt(0)
                lastPush = now
            }
            redo.clear()
            autosaveStatus = null
        }
        value = nv
    }
    val doUndo = {
        if (undo.isNotEmpty()) {
            redo.add(value)
            value = undo.removeAt(undo.lastIndex)
            lastPush = 0L
        }
    }
    val doRedo = {
        if (redo.isNotEmpty()) {
            undo.add(value)
            value = redo.removeAt(redo.lastIndex)
            lastPush = 0L
        }
    }
    val insert = { s: Sym ->
        val sel = value.selection
        val t = value.text.replaceRange(sel.min, sel.max, s.text)
        change(TextFieldValue(t, TextRange(sel.min + s.text.length - s.back)))
    }
    val moveCursor = { d: Int ->
        val pos = (value.selection.start + d).coerceIn(0, value.text.length)
        value = TextFieldValue(value.text, TextRange(pos))
    }
    val save = { showToast: Boolean, afterOk: () -> Unit ->
        if (canEdit && dirty && !saving) {
            saving = true
            autosaveStatus = "Menyimpan otomatis…"
            onSave(value.text, p.crlf) { err ->
                saving = false
                if (err == null) {
                    autosaveStatus = "Tersimpan otomatis"
                    if (showToast) PopupFeedbackBus.show("Tersimpan")
                    afterOk()
                } else {
                    autosaveStatus = null
                    saveError = err
                }
            }
        }
    }
    LaunchedEffect(p.path, value.text) {
        if (!canEdit || !dirty || saving) return@LaunchedEffect
        delay(1_500L)
        if (canEdit && latestValue.text != latestOriginal && !latestSaving) {
            save(false) {}
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (canEdit && latestValue.text != latestOriginal && !latestSaving) {
            latestOnSave(latestValue.text, p.crlf) {}
        }
    }
    DisposableEffect(p.path) {
        onDispose {
            if (canEdit && latestValue.text != latestOriginal && !latestSaving) {
                latestOnSave(latestValue.text, p.crlf) {}
            }
        }
    }
    val requestClose = { if (dirty) confirmClose = true else onClose() }
    BackHandler(enabled = true) { requestClose() }

    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val lineCount = remember(value.text) { value.text.count { it == '\n' } + 1 }
    val gutter = remember(lineCount) { (1..lineCount).joinToString("\n") }
    val big = value.text.length > 80_000
    val transformation = remember(ext, big) { if (big) VisualTransformation.None else HighlightTransformation(ext) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RectangleShape).background(Bg1)
                .pixelBorder(LineStrong).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SmallAction(Ic.Close, "Tutup file", requestClose)
            FileTypeIcon(p.name)
            Column(Modifier.weight(1f)) {
                Text(p.name, fontFamily = Mono, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        saving -> "Menyimpan otomatis…"
                        dirty -> "● BELUM DISIMPAN"
                        autosaveStatus != null -> "✓ $autosaveStatus · /${p.path}"
                        else -> "/${p.path}"
                    },
                    fontFamily = Mono,
                    fontSize = 10.sp,
                    color = when {
                        saving -> Accent
                        dirty -> Warning
                        autosaveStatus != null -> Success
                        else -> Text3
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canEdit) {
                ToolButton("Simpan", Ic.Save, primary = dirty, enabled = dirty && !saving) { save(true) {} }
            }
        }

        if (p.binary) {
            Banner(Ic.Alert, "File ini bukan teks dan tidak bisa dibuka di editor.", Warning)
        } else {
            if (!canEdit) Banner(Ic.Alert, "File lebih dari 512 KB. Hanya bisa dilihat.", Warning)
            Row(
                Modifier.fillMaxWidth().clip(RectangleShape).background(Bg1)
                    .pixelBorder(Line).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (canEdit) {
                    EditorAction(Ic.Undo, "Urungkan", enabled = undo.isNotEmpty(), onClick = doUndo)
                    EditorAction(Ic.Redo, "Ulangi", enabled = redo.isNotEmpty(), onClick = doRedo)
                }
                EditorAction(Ic.Copy, "Salin isi file") {
                    clipboard.setText(AnnotatedString(value.text))
                    PopupFeedbackBus.show("Isi file disalin")
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "$lineCount baris · UTF-8 · " + if (p.crlf) "CRLF" else "LF",
                    fontFamily = Mono,
                    fontSize = 10.sp,
                    color = Text3,
                    maxLines = 1,
                )
            }

            val shape = RectangleShape
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().clip(shape).background(TerminalBg).pixelBorder(Line),
            ) {
                val viewH = maxHeight
                val gutterW = (lineCount.toString().length * 8 + 14).dp
                val fieldMinW = (maxWidth - gutterW - 16.dp).coerceAtLeast(120.dp)
                Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) {
                    Text(
                        gutter,
                        modifier = Modifier.width(gutterW).padding(end = 8.dp),
                        textAlign = TextAlign.End,
                        fontFamily = Mono,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = Text3,
                    )
                    Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                        BasicTextField(
                            value = value,
                            onValueChange = change,
                            readOnly = !canEdit,
                            textStyle = TextStyle(fontFamily = Mono, fontSize = 12.sp, lineHeight = 18.sp, color = Text1),
                            cursorBrush = SolidColor(Accent),
                            visualTransformation = transformation,
                            modifier = Modifier.widthIn(min = fieldMinW).heightIn(min = viewH - 20.dp).padding(end = 12.dp),
                        )
                    }
                }
            }

            if (imeOpen && canEdit) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SymKey("←") { moveCursor(-1) }
                    SymKey("→") { moveCursor(1) }
                    SYMBOLS.forEach { s -> SymKey(s.label) { insert(s) } }
                }
            }
        }
    }

    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            containerColor = Bg2,
            titleContentColor = Text1,
            textContentColor = Text2,
            title = { PopupBannerHeader("Simpan perubahan?", p.name, "FR3VELORA • EDITOR") },
            text = { Text(p.name, fontFamily = Mono) },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = { save(true) { confirmClose = false; onClose() } },
                ) { Text(if (saving) "Menyimpan…" else "Simpan", color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClose = false; onClose() }) { Text("Buang", color = Danger) }
            },
        )
    }
    saveError?.let { message ->
        AlertDialog(
            onDismissRequest = { saveError = null },
            containerColor = Bg2,
            titleContentColor = Text1,
            textContentColor = Text2,
            title = { PopupBannerHeader("Gagal menyimpan", p.name, "FR3VELORA • ERROR") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { saveError = null }) { Text("Tutup", color = Accent) }
            },
        )
    }
}

@Composable
internal fun SymKey(label: String, onClick: () -> Unit) {
    val shape = RectangleShape
    Box(
        Modifier
            .heightIn(min = 34.dp)
            .widthIn(min = 38.dp)
            .clip(shape)
            .background(Bg2)
            .pixelBorder(LineStrong)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontFamily = Mono, fontSize = 14.sp, color = Text1, maxLines = 1)
    }
}

internal val KEYWORDS = setOf(
    "function", "const", "let", "var", "return", "if", "else", "for", "while", "do", "import", "export", "from",
    "class", "new", "async", "await", "try", "catch", "finally", "throw", "switch", "case", "break", "continue",
    "default", "extends", "require", "module", "exports", "true", "false", "null", "undefined", "this", "typeof",
    "def", "self", "None", "True", "False", "elif", "lambda", "with", "as", "in", "not", "and", "or", "is", "pass",
    "raise", "except", "yield", "echo", "public", "private", "protected", "static", "use", "namespace", "fn",
    "interface", "type", "enum", "implements", "void", "int", "string", "bool", "foreach", "global", "print",
    "include", "isset", "empty", "array", "package", "func", "fun", "val", "object", "override",
)

internal val SLASH_EXT = setOf("js", "mjs", "cjs", "ts", "tsx", "jsx", "php", "java", "kt", "go", "c", "cpp", "h", "css", "scss", "json")
internal val HASH_EXT = setOf("py", "sh", "bash", "rb", "yml", "yaml", "toml", "env", "conf", "ini")

internal fun tokenRegex(comment: String) = Regex(
    """($comment)|("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`)|\b(\d+(?:\.\d+)?)\b|\b([A-Za-z_][A-Za-z0-9_]*)\b""",
)

internal val TOKEN_SLASH = tokenRegex("""//.*|/\*.*?\*/|/\*.*""")
internal val TOKEN_HASH = tokenRegex("""#.*""")

internal fun highlight(line: String, ext: String): AnnotatedString {
    val re = when (ext) {
        in SLASH_EXT -> TOKEN_SLASH
        in HASH_EXT -> TOKEN_HASH
        else -> return AnnotatedString(line)
    }
    return buildAnnotatedString {
        var last = 0
        for (m in re.findAll(line)) {
            if (m.range.first > last) append(line.substring(last, m.range.first))
            val g = m.groupValues
            val color = when {
                g[1].isNotEmpty() -> Text3
                g[2].isNotEmpty() -> Success
                g[3].isNotEmpty() -> Warning
                g[4] in KEYWORDS -> Accent
                else -> null
            }
            if (color != null) withStyle(SpanStyle(color = color)) { append(m.value) } else append(m.value)
            last = m.range.last + 1
        }
        if (last < line.length) append(line.substring(last))
    }
}
