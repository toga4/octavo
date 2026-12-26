package dev.clomie.octavo.core.issue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import dev.clomie.octavo.core.design.OctavoTheme

/** [total] 件の sub-issue のうち、閉じた [closed] 件の割合を示す棒 */
@Composable
fun SubIssuesBar(
    closed: Int,
    total: Int,
    thickness: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Box(modifier.height(thickness).clip(CircleShape).background(colors.raised)) {
        Box(Modifier.fillMaxWidth(closed / total.toFloat()).height(thickness).background(colors.done))
    }
}
