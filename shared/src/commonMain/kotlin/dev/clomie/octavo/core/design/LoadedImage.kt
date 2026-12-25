package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

/**
 * 読み込んで見せる画像。Coil の `AsyncImage` の代わりに使う。
 *
 * 一覧の行が画面の外へ出ると、Coil は読み込みをやめ、行が戻ると、Compose が新しい指定を伝えるのを待って読み直す。
 * ところが、Compose は前と等しい指定を伝えない。そのままでは、読み終える前に外へ出た画像が、戻っても空のまま残る。
 */
@Composable
fun LoadedImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    onState: (AsyncImagePainter.State) -> Unit = {},
) {
    val currentOnState by rememberUpdatedState(onState)
    // 行が画面の外へ出ると、remember は値を忘れる。戻るたびに新しい関数を渡し、前と等しくない指定にする
    val listener = remember { { state: AsyncImagePainter.State -> currentOnState(state) } }
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        onState = listener,
        contentScale = contentScale,
        modifier = modifier,
    )
}
