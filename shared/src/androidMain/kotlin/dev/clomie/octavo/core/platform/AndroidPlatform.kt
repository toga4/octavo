package dev.clomie.octavo.core.platform

import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dev.clomie.octavo.core.artifact.WebViewPageRenderer
import dev.clomie.octavo.core.formula.SandboxScriptEngine
import dev.clomie.octavo.core.github.EncryptedTokenStore
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.TokenStore
import dev.clomie.octavo.core.markdown.WebViewDiagramRenderer
import dev.clomie.octavo.core.settings.AppTheme
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Dispatcher
import okio.FileSystem
import okio.Path.Companion.toOkioPath

class AndroidPlatform(
    private val context: Context,
) : Platform {
    override val version: String =
        context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName
            .orEmpty()
    override val httpEngine: HttpClientEngine =
        OkHttp.create {
            // OkHttp の既定は 5 で、GitHubClient が送ってよいと決めた要求まで待たせる
            config { dispatcher(Dispatcher().apply { maxRequestsPerHost = GitHubClient.MAX_CONCURRENT_REQUESTS }) }
        }
    override val tokenStore: TokenStore = EncryptedTokenStore.withKeystore(context)
    override val fileSystem = FileSystem.SYSTEM
    override val downloadService = AndroidDownloadService(context)
    override val diagramRenderer = WebViewDiagramRenderer
    override val pageRenderer get() = WebViewPageRenderer.takeIf { it.isSupported }
    override val dataDirectory = context.filesDir.toOkioPath()
    private val apps = OtherApps(context)

    override fun useImageLoader(create: (PlatformContext) -> ImageLoader) = SingletonImageLoader.setSafe(create)

    override suspend fun openScriptEngine() = SandboxScriptEngine.open(context)

    override fun openInBrowser(url: String) = apps.browse(url)

    override fun share(link: SharedLink) = apps.share(link)

    override fun shareText(text: String) = apps.shareText(text)

    override fun copyText(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Octavo", text))
        // Android 13 からは、コピーしたことを OS が伝える
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun opensGitHubLinks(): Boolean {
        val state =
            context
                .getSystemService(DomainVerificationManager::class.java)
                .getDomainVerificationUserState(context.packageName) ?: return false
        return state.isLinkHandlingAllowed &&
            state.hostToStateMap["github.com"] == DomainVerificationUserState.DOMAIN_STATE_SELECTED
    }

    override fun useTheme(theme: AppTheme) =
        context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (theme) {
                // 説明には時刻や場所で切り替えるとあるが、アプリごとの配色では、端末の設定に従う
                AppTheme.System -> UiModeManager.MODE_NIGHT_AUTO

                AppTheme.Light -> UiModeManager.MODE_NIGHT_NO

                AppTheme.Dark -> UiModeManager.MODE_NIGHT_YES
            },
        )

    override fun openLinkSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
