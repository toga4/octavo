package dev.clomie.octavo.core.platform

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.net.toUri

/** [url] のファイルを、端末のダウンロードのディレクトリに [name] の名前で保存する。Android 10 からは、権限が要らない */
internal fun Context.saveToDownloads(
    url: String,
    name: String,
) {
    val request =
        DownloadManager
            .Request(url.toUri())
            .setTitle(name)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
    // GitHub は、どのファイルも種類の分からないものとして返す。種類を伝えないと、通知を押しても APK をインストールできない
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
    if (type != null) {
        val _ = request.setMimeType(type)
    }
    val _ = getSystemService(DownloadManager::class.java).enqueue(request)
}
