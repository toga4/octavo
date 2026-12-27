package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * GitHub の応答を待っている間に回る印。[RefreshBox] の丸の中と同じ形にする。
 *
 * CI が動いていることのように、GitHub にあるものの状態は、回らない `Glyph.Running` で示す。
 */
@Composable
fun Spinner(
    modifier: Modifier = Modifier,
    description: String = "Loading",
    size: Dp = 16.dp,
    tint: Color = OctavoTheme.colors.subtle,
) = CircularProgressIndicator(
    modifier.size(size).semantics { contentDescription = description },
    color = tint,
    strokeWidth = size / 8,
)

/** 一覧やメニューの続きを読み終えるまで、その所に置く行 */
@Composable
fun LoadingRow(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Spinner() }

/** 画面の中身を読んでいる間、[RefreshBox] と同じ丸を上に見せる枠。引いても読み直さない */
@Composable
fun LoadingBox(
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) = RefreshBox(isLoading, onRefresh = {}, modifier, isEnabled = false, content)
