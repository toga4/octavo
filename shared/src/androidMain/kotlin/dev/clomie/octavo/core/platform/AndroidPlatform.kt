package dev.clomie.octavo.core.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.provider.Settings
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dev.clomie.octavo.core.formula.SandboxScriptEngine
import dev.clomie.octavo.core.github.EncryptedTokenStore
import dev.clomie.octavo.core.github.TokenStore
import dev.clomie.octavo.core.markdown.WebViewDiagramRenderer
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okio.FileSystem
import okio.Path.Companion.toOkioPath

class AndroidPlatform(
    private val context: Context,
) : Platform {
    override val httpEngine: HttpClientEngine = OkHttp.create()
    override val tokenStore: TokenStore = EncryptedTokenStore.withKeystore(context)
    override val fileSystem = FileSystem.SYSTEM
    override val downloadService = AndroidDownloadService(context)
    override val diagramRenderer = WebViewDiagramRenderer
    override val dataDirectory = context.filesDir.toOkioPath()

    override fun useImageLoader(create: (PlatformContext) -> ImageLoader) = SingletonImageLoader.setSafe(create)

    override suspend fun openScriptEngine() = SandboxScriptEngine.open(context)

    override fun openInBrowser(url: String) {
        val browser = browserPackage()
        if (browser == null) {
            Toast.makeText(context, "ブラウザが無い", Toast.LENGTH_SHORT).show()
            return
        }
        // Custom Tabs に対応していれば、ログイン済みの状態のまま、アプリの上に重ねて開く
        val intent =
            CustomTabsIntent
                .Builder()
                .setShowTitle(true)
                .build()
                .intent
        intent.setPackage(browser)
        intent.setData(url.toUri())
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** 既定のブラウザ。既定が決まっていなければ、入っているブラウザのどれか */
    private fun browserPackage(): String? {
        CustomTabsClient.getPackageName(context, null)?.let { return it }
        // example.com を受け取るアプリはブラウザだけなので、github.com を受け取るアプリを選ばない
        val intent = Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        val packages = context.packageManager
        val default =
            packages.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        val installed =
            packages
                .queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
                .map { it.activityInfo.packageName }
        // 既定が無いと、OS はアプリを選ぶ画面を返す
        return default?.activityInfo?.packageName?.takeIf { it in installed } ?: installed.firstOrNull()
    }

    override fun copyText(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Octavo", text))
    }

    override fun opensGitHubLinks(): Boolean {
        val state =
            context
                .getSystemService(DomainVerificationManager::class.java)
                .getDomainVerificationUserState(context.packageName) ?: return false
        return state.isLinkHandlingAllowed &&
            state.hostToStateMap["github.com"] == DomainVerificationUserState.DOMAIN_STATE_SELECTED
    }

    override fun openLinkSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, "package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
