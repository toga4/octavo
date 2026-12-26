package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 下へ引くと読み直す枠。[content] がまだ無くても広がり、読み込みの印を中央に見せる */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    /** false なら、引いても読み直さない */
    isEnabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) = PullToRefreshBox(isRefreshing, onRefresh, modifier.fillMaxSize(), enabled = isEnabled, content = content)
