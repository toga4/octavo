package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.maxBitmapSize
import coil3.size.Size
import coil3.svg.SvgDecoder

@Composable
internal fun rememberImageRequest(
    url: String,
    maxSize: Size,
): ImageRequest {
    val context = LocalPlatformContext.current
    return remember(context, url, maxSize) { imageRequest(context, url, maxSize) }
}

/**
 * 本文の画像の取得。画像を元の大きさで読み、[maxSize] より大きい画像だけを縮める。
 *
 * 画像のホストには、GitHub のトークンを送らない。Coil は、アプリの [dev.clomie.octavo.core.github.GitHubClient] とは別の通信を使う。
 */
internal fun imageRequest(
    context: PlatformContext,
    url: String,
    maxSize: Size,
): ImageRequest {
    val key = imageKey(url)
    return ImageRequest
        .Builder(context)
        .data(url)
        // 大きさを指定すると、SVG はその大きさに広がり、バッジのような小さい画像が画面の幅いっぱいになる
        .size(Size.ORIGINAL)
        .maxBitmapSize(maxSize)
        .decoderFactory(SvgFactory)
        .memoryCacheKey("$key $maxSize")
        .diskCacheKey(key)
        .build()
}

/** 拡大してもぼやけないように、SVG を画素に直さずに描く */
private val SvgFactory = SvgDecoder.Factory(renderToBitmap = false)

/**
 * 画像を見分ける文字列。
 *
 * GitHub に添付した画像の URL は、読み直すたびに変わる期限と署名を、`?` の後ろに含む。
 */
internal fun imageKey(url: String): String =
    if (url.startsWith("https://private-user-images.githubusercontent.com/")) url.substringBefore('?') else url

internal fun MarkdownImage.urlFor(isDark: Boolean): String = darkUrl?.takeIf { isDark } ?: url

/** 本文の中に見せる画像の画素数。大きい画像を、そのままの大きさでメモリに置かない */
internal val InlineImage = Size(1440, 4096)

/** 全画面で拡大する画像の画素数。これより大きい画像は、多くの端末の GPU で描けない */
internal val FullImage = Size(4096, 4096)
