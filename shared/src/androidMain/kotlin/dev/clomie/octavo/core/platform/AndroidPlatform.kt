package dev.clomie.octavo.core.platform

import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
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
import dev.clomie.octavo.core.settings.AppTheme
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okio.FileSystem
import okio.Path.Companion.toOkioPath

class AndroidPlatform(
    private val context: Context,
) : Platform {
    override val version: String =
        context.packageManager
            .getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            .versionName
            .orEmpty()
    override val httpEngine: HttpClientEngine = OkHttp.create()
    override val tokenStore: TokenStore = EncryptedTokenStore.withKeystore(context)
    override val fileSystem = FileSystem.SYSTEM
    override val downloadService = AndroidDownloadService(context)
    override val diagramRenderer = WebViewDiagramRenderer
    override val dataDirectory = context.filesDir.toOkioPath()

    override fun useImageLoader(create: (PlatformContext) -> ImageLoader) = SingletonImageLoader.setSafe(create)

    override suspend fun openScriptEngine() = SandboxScriptEngine.open(context)

    override fun openInBrowser(url: String) {
        // ブラウザは https のほかのリンクを受け取らず、指定して開くとアプリが落ちる
        if (url.startsWith(MAIL_SCHEME, ignoreCase = true)) return writeMail(url)
        val browser = browserPackage() ?: return warn("No browser found")
        // Custom Tabs に対応していれば、ログイン済みの状態のまま、アプリの上に重ねて開く
        val intent =
            CustomTabsIntent
                .Builder()
                .setShowTitle(true)
                .build()
                .intent
        intent.setPackage(browser)
        intent.setData(url.toUri())
        start(intent, "Can't open this link")
    }

    private fun writeMail(url: String) = start(Intent(Intent.ACTION_SENDTO, url.toUri()), "No email app found")

    /** [intent] を受け取るアプリが無ければ、[problem] を伝える */
    private fun start(
        intent: Intent,
        problem: String,
    ) = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        warn(problem)
    }

    private fun warn(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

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

    override fun share(link: SharedLink) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        // このアプリも共有された URL を開けるため、送り先に並べない
        val toOwn = Intent(send).setPackage(context.packageName)
        val own =
            context.packageManager
                .queryIntentActivities(toOwn, PackageManager.ResolveInfoFlags.of(0))
                .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
        send.putExtra(Intent.EXTRA_TEXT, link.url).putExtra(Intent.EXTRA_TITLE, link.title)
        start(
            Intent.createChooser(send, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, own.toTypedArray()),
            "No app to share with",
        )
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

    private companion object {
        const val MAIL_SCHEME = "mailto:"
    }
}
