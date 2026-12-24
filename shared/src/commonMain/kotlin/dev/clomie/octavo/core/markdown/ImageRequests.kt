package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Size

/**
 * 本文の画像の取得。
 *
 * 画像のホストには、GitHub のトークンを送らない。Coil は、アプリの [dev.clomie.octavo.core.github.GitHubClient] とは別の通信を使う。
 */
@Composable
internal fun rememberImageRequest(
    url: String,
    size: Size = Size(MAX_PIXELS, Dimension.Undefined),
): ImageRequest {
    val context = LocalPlatformContext.current
    return remember(context, url, size) {
        val key = imageKey(url)
        ImageRequest
            .Builder(context)
            .data(url)
            .size(size)
            .memoryCacheKey("$key $size")
            .diskCacheKey(key)
            .build()
    }
}

/**
 * 画像を見分ける文字列。
 *
 * GitHub に添付した画像の URL は、読み直すたびに変わる期限と署名を、`?` の後ろに含む。
 */
internal fun imageKey(url: String): String =
    if (url.startsWith("https://private-user-images.githubusercontent.com/")) url.substringBefore('?') else url

internal fun MarkdownImage.urlFor(isDark: Boolean): String = darkUrl?.takeIf { isDark } ?: url

/** 本文の中に見せる画像の幅の画素数。大きい画像を、そのままの大きさでメモリに置かない */
private const val MAX_PIXELS = 1440
