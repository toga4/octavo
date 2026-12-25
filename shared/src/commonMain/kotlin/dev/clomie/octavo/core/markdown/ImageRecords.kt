package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.ui.geometry.Size
import coil3.compose.AsyncImagePainter

/**
 * 本文の画像の、読めた大きさと、読めなかった URL の記録。
 *
 * 一覧の項目は、画面の外へ出ると状態を失う。項目に戻るたびに高さが変わったり、本文を読み直したりしないように、一覧の外で持つ。
 */
@Stable
internal class ImageRecords(
    private val onReload: () -> Unit,
) {
    private val sizes = mutableStateMapOf<String, Size>()
    private val failedUrls = mutableStateSetOf<String>()

    /** 期限が切れたとみなして、本文の読み直しを頼んだ画像 */
    private val reloadedKeys = mutableSetOf<String>()

    fun sizeOf(url: String): Size = sizes[imageKey(url)] ?: Size.Unspecified

    fun isFailed(url: String): Boolean = url in failedUrls

    fun onState(
        url: String,
        state: AsyncImagePainter.State,
    ) = when (state) {
        is AsyncImagePainter.State.Success -> {
            onLoad(url, state.painter.intrinsicSize)
        }

        is AsyncImagePainter.State.Error -> {
            onFailure(url)
        }

        AsyncImagePainter.State.Empty, is AsyncImagePainter.State.Loading -> {}
    }

    private fun onLoad(
        url: String,
        size: Size,
    ) {
        val key = imageKey(url)
        sizes[key] = size
        val _ = reloadedKeys.remove(key)
    }

    /**
     * 添付した画像は、期限が切れたとみなして本文を読み直す。読み直すと、新しい URL が届く。
     *
     * 新しい URL でも読めなければ、読み直しを繰り返さない。
     */
    private fun onFailure(url: String) {
        val _ = failedUrls.add(url)
        val key = imageKey(url)
        if (url != key && reloadedKeys.add(key)) onReload()
    }

    /** 利用者が読み直したときに、読めなかった画像をもう一度読む */
    fun retry() {
        failedUrls.clear()
        reloadedKeys.clear()
    }
}
