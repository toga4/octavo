package dev.clomie.octavo.core.platform

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri

/** ブラウザや共有の送り先のような、端末のほかのアプリを開く */
internal class OtherApps(
    private val context: Context,
) {
    fun browse(url: String) {
        // ブラウザは https のほかのリンクを受け取らず、指定して開くとアプリが落ちる
        if (url.startsWith(MAIL_SCHEME, ignoreCase = true)) return writeMail(url)
        val link = url.toUri()
        // リポジトリのサイトには、`file:` のような URL も登録できる。それをほかのアプリに渡すと、OS がこのアプリを落とす
        if (link.scheme?.lowercase() !in WebSchemes) return warn(UNOPENABLE)
        val browser = browserPackage() ?: return warn("No browser found")
        // Custom Tabs に対応していれば、ログイン済みの状態のまま、アプリの上に重ねて開く
        val intent =
            CustomTabsIntent
                .Builder()
                .setShowTitle(true)
                .build()
                .intent
        intent.setPackage(browser)
        intent.setData(link)
        start(intent, UNOPENABLE)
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
        val default = packages.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val installed =
            packages.queryIntentActivities(intent, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }
        // 既定が無いと、OS はアプリを選ぶ画面を返す
        return default?.activityInfo?.packageName?.takeIf { it in installed } ?: installed.firstOrNull()
    }

    fun share(link: SharedLink) =
        send { putExtra(Intent.EXTRA_TEXT, link.url).putExtra(Intent.EXTRA_TITLE, link.title) }

    fun shareText(text: String) {
        // 長すぎる文字を渡すと、OS がこのアプリを落とす
        if (text.length > MAX_TEXT) return warn("Too long to share")
        send { putExtra(Intent.EXTRA_TEXT, text) }
    }

    private fun send(put: Intent.() -> Intent) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        // このアプリも共有された URL を開けるため、送り先に並べない
        val toOwn = Intent(send).setPackage(context.packageName)
        val own =
            context.packageManager
                .queryIntentActivities(toOwn, 0)
                .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
        start(
            Intent.createChooser(send.put(), null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, own.toTypedArray()),
            "No app to share with",
        )
    }

    private companion object {
        const val MAIL_SCHEME = "mailto:"
        const val UNOPENABLE = "Can't open this link"

        /** Android の入力欄が、選んだ文字を共有するときの上限と同じ文字数 */
        const val MAX_TEXT = 100_000
        val WebSchemes = setOf("http", "https")
    }
}
