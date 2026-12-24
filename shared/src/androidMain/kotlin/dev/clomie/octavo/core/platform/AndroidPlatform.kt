package dev.clomie.octavo.core.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import dev.clomie.octavo.core.github.EncryptedTokenStore
import dev.clomie.octavo.core.github.TokenStore
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

class AndroidPlatform(
    private val context: Context,
) : Platform {
    override val httpEngine: HttpClientEngine = OkHttp.create()
    override val tokenStore: TokenStore = EncryptedTokenStore.withKeystore(context)

    override fun openInBrowser(url: String) {
        val intent =
            CustomTabsIntent
                .Builder()
                .setShowTitle(true)
                .build()
                .intent
        intent.setPackage(browserPackage())
        intent.setData(url.toUri())
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** 既定のブラウザ。Custom Tabs に対応していれば、ログイン済みの状態のまま、アプリの上に重ねて開く */
    private fun browserPackage(): String? =
        CustomTabsClient.getPackageName(context, null)
            // example.com を受け取るアプリはブラウザだけなので、github.com を受け取るアプリを選ばない
            ?: context.packageManager
                .resolveActivity(
                    Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).addCategory(Intent.CATEGORY_BROWSABLE),
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )?.activityInfo
                ?.packageName

    override fun copyText(text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Octavo", text))
    }
}
