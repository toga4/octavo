package dev.clomie.octavo.core.platform

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import java.io.IOException

/** 端末のダウンロードのディレクトリに保存する。Android 10 からは、権限が要らない */
class AndroidDownloadService(
    context: Context,
) : DownloadService {
    private val manager = context.getSystemService(DownloadManager::class.java)

    override fun start(
        url: String,
        name: String,
    ): Long {
        val cause =
            try {
                return manager.enqueue(request(url, name))
            } catch (e: IllegalArgumentException) {
                // 利用者が、設定でダウンロードのアプリを無効にしている
                e
            } catch (e: IllegalStateException) {
                // ダウンロードのディレクトリを作れない
                e
            }
        throw IOException("Can't start the download", cause)
    }

    private fun request(
        url: String,
        name: String,
    ): DownloadManager.Request {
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
        return request
    }

    override fun stateOf(id: Long): DownloadState? =
        manager.query(DownloadManager.Query().setFilterById(id))?.use { if (it.moveToFirst()) it.toState() else null }

    override fun cancel(id: Long) {
        val _ = manager.remove(id)
    }

    private fun Cursor.toState(): DownloadState =
        when (getInt(getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                DownloadState.Saved
            }

            DownloadManager.STATUS_FAILED -> {
                DownloadState.Failed
            }

            else -> {
                DownloadState.Running(
                    bytes = getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    // 大きさが分からない間は -1 になる
                    total = getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 },
                )
            }
        }
}
