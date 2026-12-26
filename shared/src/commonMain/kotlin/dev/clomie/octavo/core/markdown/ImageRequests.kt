package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntSize
import coil3.Image
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.maxBitmapSize
import coil3.size.Size
import coil3.svg.Svg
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
 * リポジトリの中の画像だけは、[dev.clomie.octavo.core.code.RepositoryImages] が GitHub の API から読む。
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

/**
 * 見せる大きさ [size] (px) が決まっている SVG の取得。
 *
 * GPU によっては、文字のように細かい図形の縁がぎざぎざになる。そのため、CPU で画素に直してから見せる。
 */
@Composable
internal fun rememberDrawnRequest(
    url: String,
    size: IntSize,
): ImageRequest {
    val context = LocalPlatformContext.current
    return remember(context, url, size) {
        ImageRequest
            .Builder(context)
            .data(url)
            .size(size.width, size.height)
            .decoderFactory(DrawnSvgFactory)
            .build()
    }
}

/** 拡大してもぼやけないように、SVG を画素に直さずに描く */
@OptIn(ExperimentalCoilApi::class)
private val SvgFactory =
    SvgDecoder.Factory(parser = { SizedSvg(Svg.Parser.DEFAULT.parse(it)) }, renderToBitmap = false)

@OptIn(ExperimentalCoilApi::class)
private val DrawnSvgFactory =
    SvgDecoder.Factory(parser = { SizedSvg(Svg.Parser.DEFAULT.parse(it)) }, renderToBitmap = true)

/**
 * 描く先の大きさに左右されない SVG。
 *
 * [SvgDecoder] は、幅と高さを「描く先の 100%」にする。
 * Android では、描く先の大きさは拡大した後の画素の数なので、その上にもう一度拡大がかかり、左上だけが見える。
 */
@OptIn(ExperimentalCoilApi::class)
private class SizedSvg(
    private val svg: Svg,
) : Svg by svg {
    override fun asImage(
        width: Int,
        height: Int,
    ): Image {
        svg.width("${width}px")
        svg.height("${height}px")
        return svg.asImage(width, height)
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

/** 本文の中に見せる画像の画素数。大きい画像を、そのままの大きさでメモリに置かない */
internal val InlineImage = Size(1440, 4096)

/** 全画面で拡大する画像の画素数。これより大きい画像は、多くの端末の GPU で描けない */
internal val FullImage = Size(4096, 4096)
