package id.fr3velora

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.ciDataStore by preferencesDataStore(name = "github_ci")

/**
 * Setelan untuk pipeline Build & Preview via GitHub Actions.
 * Disimpan di DataStore terpisah ("github_ci") supaya tidak bercampur
 * dengan AppSettings/SettingsRepo (webhost & tunnel) yang sudah ada.
 */
data class CiSettings(
    val owner: String = "",
    val repo: String = "",
    val branch: String = "main",
    val token: String = "",
    val previewWorkflowFile: String = "preview.yml",
    val buildWorkflowFile: String = "build-apk.yml",
) {
    val configured: Boolean get() = owner.isNotBlank() && repo.isNotBlank() && token.isNotBlank()
}

object CiSettingsRepo {

    private object K {
        val OWNER = stringPreferencesKey("owner")
        val REPO = stringPreferencesKey("repo")
        val BRANCH = stringPreferencesKey("branch")
        val TOKEN = stringPreferencesKey("token")
        val PREVIEW_WF = stringPreferencesKey("preview_workflow")
        val BUILD_WF = stringPreferencesKey("build_workflow")
    }

    val embeddedConfigured: Boolean
        get() = BuildConfig.GH_OWNER.isNotBlank() &&
            BuildConfig.GH_REPO.isNotBlank() &&
            BuildConfig.GH_TOKEN.isNotBlank()

    fun flow(ctx: Context): Flow<CiSettings> = ctx.applicationContext.ciDataStore.data.map { p ->
        CiSettings(
            owner = p[K.OWNER]?.takeIf { it.isNotBlank() } ?: BuildConfig.GH_OWNER,
            repo = p[K.REPO]?.takeIf { it.isNotBlank() } ?: BuildConfig.GH_REPO,
            branch = p[K.BRANCH]?.takeIf { it.isNotBlank() } ?: BuildConfig.GH_BRANCH.ifBlank { "main" },
            token = p[K.TOKEN]?.takeIf { it.isNotBlank() } ?: BuildConfig.GH_TOKEN,
            previewWorkflowFile = p[K.PREVIEW_WF]?.takeIf { it.isNotBlank() } ?: "preview.yml",
            buildWorkflowFile = p[K.BUILD_WF]?.takeIf { it.isNotBlank() } ?: "build-apk.yml",
        )
    }

    suspend fun current(ctx: Context): CiSettings = flow(ctx).first()

    suspend fun save(ctx: Context, s: CiSettings) {
        ctx.applicationContext.ciDataStore.edit { p ->
            p[K.OWNER] = s.owner
            p[K.REPO] = s.repo
            p[K.BRANCH] = s.branch
            p[K.TOKEN] = s.token
            p[K.PREVIEW_WF] = s.previewWorkflowFile
            p[K.BUILD_WF] = s.buildWorkflowFile
        }
    }

    fun toConfig(s: CiSettings): GitHubCi.Config =
        GitHubCi.Config(owner = s.owner, repo = s.repo, branch = s.branch, token = s.token)
}
