package dev.clomie.octavo.core.find

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.clomie.octavo.core.design.HeaderShape

/** 画面の中を探す操作。探せる中身が [rememberFindControl] で作り、上のバーと右下のボタンが使う */
@Immutable
class FindControl internal constructor(
    val finding: Finding<*>,
    /** 何を探すか */
    val hint: String,
    /** まだ読んでいない中身があり、[finding] より多く見つかることがある */
    val hasMore: Boolean = false,
    val onFind: (FindAction) -> Unit,
)

/**
 * 探した結果が変わったときにだけ作り直す。
 *
 * 描くたびに作り直すと、受け取った見出しが、中身をもう一度描かせることがある。このとき、描き直しが終わらない。
 */
@Composable
fun rememberFindControl(
    finding: Finding<*>,
    hint: String,
    hasMore: Boolean = false,
    onFind: (FindAction) -> Unit,
): FindControl {
    val currentOnFind by rememberUpdatedState(onFind)
    return remember(finding, hint, hasMore) { FindControl(finding, hint, hasMore) { currentOnFind(it) } }
}

/** 見出しの下に、中身を置く枠。中身の側が、今の操作に合う見出しの形と、上のバーに置く検索を渡す。探せなければ、検索は null にする */
typealias HeaderFrame = @Composable (shape: HeaderShape, find: FindControl?, content: @Composable () -> Unit) -> Unit
