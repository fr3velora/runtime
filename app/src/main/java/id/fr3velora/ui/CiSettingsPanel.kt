package id.fr3velora

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch

/**
 * Panel setelan baru: "Build & Preview via GitHub".
 * Dipanggil dari SettingsScreen.kt (satu baris tambahan). Berdiri sendiri,
 * tidak ikut campur dengan form/anyDirty/vm.save yang sudah ada di layar itu.
 */
@Composable
internal fun CiSettingsPanel() {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val scope = rememberCoroutineScope()

    var loaded by remember { mutableStateOf(false) }
    var owner by remember { mutableStateOf("") }
    var repo by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("main") }
    var token by remember { mutableStateOf("") }
    var previewWf by remember { mutableStateOf("preview.yml") }
    var buildWf by remember { mutableStateOf("build-apk.yml") }

    LaunchedEffect(Unit) {
        val s = CiSettingsRepo.current(app)
        owner = s.owner
        repo = s.repo
        branch = s.branch
        token = s.token
        previewWf = s.previewWorkflowFile
        buildWf = s.buildWorkflowFile
        loaded = true
    }

    Panel {
        SectionHead(
            icon = Ic.Cloud,
            title = "Build & Preview via GitHub",
            subtitle = "Tombol Preview & Build APK memakai GitHub Actions, bukan proot di HP",
        )

        if (CiSettingsRepo.embeddedConfigured) {
            Banner(
                icon = Ic.Check,
                text = "Key GitHub sudah tertanam di APK (BuildConfig) — langsung siap pakai tanpa perlu isi manual.",
                color = Accent,
            )
        }

        Field(
            value = owner,
            onChange = { owner = it.trim() },
            label = "Pemilik repo (owner)",
            icon = Ic.User,
            placeholder = "mis. nama-github-kamu",
            compact = true,
        )
        Field(
            value = repo,
            onChange = { repo = it.trim() },
            label = "Nama repo",
            icon = Ic.Hash,
            placeholder = "mis. fr3velora",
            compact = true,
        )
        Field(
            value = branch,
            onChange = { branch = it.trim() },
            label = "Branch",
            icon = Ic.Package,
            placeholder = "main",
            compact = true,
        )
        Field(
            value = token,
            onChange = { token = it.trim() },
            label = "GitHub token (fine-grained PAT)",
            icon = Ic.Key,
            placeholder = "github_pat_xxx",
            visual = PasswordVisualTransformation(),
            compact = true,
        )
        Field(
            value = previewWf,
            onChange = { previewWf = it.trim() },
            label = "File workflow Preview",
            icon = Ic.Play,
            placeholder = "preview.yml",
            compact = true,
        )
        Field(
            value = buildWf,
            onChange = { buildWf = it.trim() },
            label = "File workflow Build APK",
            icon = Ic.Package,
            placeholder = "build-apk.yml",
            compact = true,
        )

        Banner(
            icon = Ic.Alert,
            text = "Token hanya tersimpan lokal di HP ini. Pakai fine-grained PAT khusus repo ini " +
                "dengan izin Contents: write & Actions: write saja — jangan PAT classic penuh.",
            color = Warning,
        )

        if (!loaded) {
            GhostButton(
                text = "Memuat…",
                icon = Ic.Refresh,
                enabled = false,
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                compact = true,
            )
        } else {
            PrimaryActionButton(
                text = "Simpan setelan GitHub",
                icon = Ic.Save,
                container = Accent,
                content = Ink,
                onClick = {
                    scope.launch {
                        CiSettingsRepo.save(
                            app,
                            CiSettings(
                                owner = owner,
                                repo = repo,
                                branch = branch.ifBlank { "main" },
                                token = token,
                                previewWorkflowFile = previewWf.ifBlank { "preview.yml" },
                                buildWorkflowFile = buildWf.ifBlank { "build-apk.yml" },
                            ),
                        )
                        PopupFeedbackBus.show("Setelan GitHub disimpan")
                    }
                },
            )
        }
    }
}
