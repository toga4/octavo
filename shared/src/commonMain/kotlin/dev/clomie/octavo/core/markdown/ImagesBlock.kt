package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ZoomBox

/** 続いて並ぶ画像。幅に収まるだけ横に並べる */
@Composable
internal fun ImagesBlock(
    block: MarkdownBlock.Images,
    actions: MarkdownActions,
) {
    val horizontal =
        when (block.alignment) {
            MarkdownAlignment.Start -> Alignment.Start
            MarkdownAlignment.Center -> Alignment.CenterHorizontally
            MarkdownAlignment.End -> Alignment.End
        }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, horizontal),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = if (block.alignment == MarkdownAlignment.Start) Modifier else Modifier.fillMaxWidth(),
    ) {
        block.images.forEach { BlockImage(it, actions) }
    }
}

@Composable
private fun BlockImage(
    image: MarkdownImage,
    actions: MarkdownActions,
) {
    val url = image.urlFor(OctavoTheme.colors.isDark)
    val loaded = actions.images.sizeOf(url)
    var isOpen by rememberSaveable(imageKey(url)) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val open = { if (image.link == null) isOpen = true else uriHandler.openUri(image.link) }

    if (actions.images.isFailed(url)) {
        MissingImage(image, onClick = { uriHandler.openUri(image.link ?: url) })
    } else {
        AsyncImage(
            model = rememberImageRequest(url, InlineImage),
            contentDescription = image.description,
            onState = { state ->
                when (state) {
                    is AsyncImagePainter.State.Success -> {
                        actions.images.onLoad(url, state.painter.intrinsicSize)
                    }

                    is AsyncImagePainter.State.Error -> {
                        actions.images.onFailure(url)
                    }

                    else -> {}
                }
            },
            modifier =
                Modifier
                    .imageSize(image, loaded)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (loaded.isSpecified) OctavoTheme.colors.background else OctavoTheme.colors.surface)
                    .clickable(
                        onClickLabel = if (image.link == null) "拡大" else "リンクを開く",
                        role = Role.Button,
                        onClick = open,
                    ),
        )
    }
    if (isOpen) {
        FullScreenDialog(onClose = { isOpen = false }) {
            ZoomBox(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = rememberImageRequest(url, FullImage),
                    contentDescription = image.description,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** 読めなかった画像。押すと、ブラウザで開く */
@Composable
private fun MissingImage(
    image: MarkdownImage,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, colors.line, RoundedCornerShape(6.dp))
                .clickable(onClickLabel = "ブラウザで開く", role = Role.Button, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        GlyphIcon(Glyph.Picture, "読めない画像", size = 15.dp, tint = colors.subtle)
        Text(image.description, style = OctavoTheme.type.meta, color = colors.subtle)
    }
}

/**
 * 画像の大きさ。Web と同じく、本文の指定を先に使い、指定が無ければ [loaded] の画素の数を dp とする。
 *
 * 画面の幅と一定の高さに収まるように、縦横の比を保って縮める。
 */
private fun Modifier.imageSize(
    image: MarkdownImage,
    loaded: Size,
): Modifier {
    val width = (image.width as? MarkdownImage.Length.Dp)?.value?.toFloat()
    val height = image.height?.toFloat()
    val ratio =
        when {
            width != null && height != null -> width / height

            loaded.isSpecified && loaded.height > 0 -> loaded.width / loaded.height

            // 大きさが分からない間は、仮の高さを空けておく
            else -> return width(width?.dp ?: PlaceholderWidth).height(height?.dp ?: PlaceholderHeight)
        }
    val natural =
        when (val length = image.width) {
            is MarkdownImage.Length.Dp -> length.value.toFloat()
            is MarkdownImage.Length.Fraction -> return fillMaxWidth(length.value).aspectRatio(ratio)
            null -> height?.times(ratio) ?: loaded.width
        }
    return widthIn(max = minOf(natural, MAX_HEIGHT * ratio).dp).fillMaxWidth().aspectRatio(ratio)
}

private val PlaceholderWidth = 160.dp
private val PlaceholderHeight = 100.dp

/** 縦に長い画面の画像でも、前後の文と一緒に見える高さ */
private const val MAX_HEIGHT = 420f
