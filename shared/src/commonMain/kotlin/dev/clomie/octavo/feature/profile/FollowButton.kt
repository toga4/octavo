package dev.clomie.octavo.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text

/** フォローを付け外しするボタン。フォローしているかどうかも、このボタンで見せる */
@Composable
internal fun FollowButton(
    isFollowed: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isFollowed) {
        OutlinedPillButton({ onChange(false) }, modifier, enabled, minHeight = 34.dp, contentPadding = 13.dp) {
            Text("Following")
        }
    } else {
        PillButton({ onChange(true) }, modifier, enabled, minHeight = 34.dp, contentPadding = 16.dp) {
            Text("Follow")
        }
    }
}
