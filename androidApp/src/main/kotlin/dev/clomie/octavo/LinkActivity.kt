package dev.clomie.octavo

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import dev.clomie.octavo.core.github.GitHubLink

/**
 * ほかのアプリで押した github.com のリンクを受け取り、開き先に渡す。自分の画面は見せない。
 *
 * 画面の無い URL を [MainActivity] からブラウザに渡すと、ブラウザを閉じたときに、リンクを押したアプリではなく、このアプリに戻る。
 */
class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.data?.let(::open)
        // Theme.NoDisplay の activity は、画面を出す前に終わらないと、OS がアプリを落とす
        finish()
    }

    private fun open(link: Uri) {
        val url = link.toString()
        if (GitHubLink.of(url) is GitHubLink.Unsupported) {
            (application as OctavoApplication).container.platform.openInBrowser(url)
        } else {
            startActivity(Intent(Intent.ACTION_VIEW, link, this, MainActivity::class.java))
        }
    }
}
