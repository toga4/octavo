package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton

/** マージのボタンの見た目。マージできるかを、文ではなく色で示す */
internal enum class MergeLook {
    /** マージでき、CI がすべて成功している */
    Clean,

    /** マージできるが、一部のチェックが失敗しているか、終わっていない */
    Allowed,

    Blocked,

    /** 鍵を開けて、ルールを bypass する */
    Bypass,
    ;

    companion object {
        fun of(
            pull: Pull,
            status: MergeStatus,
            merging: Merging,
        ): MergeLook =
            when {
                merging.bypasses(status) -> Bypass
                !status.isAllowed -> Blocked
                pull.checks.failed.isEmpty() && pull.checks.running == 0 -> Clean
                else -> Allowed
            }
    }
}

private fun MergeLook.container(colors: OctavoColors): Color =
    when (this) {
        MergeLook.Clean -> colors.added
        MergeLook.Allowed -> Color.Transparent
        MergeLook.Blocked -> colors.surface
        MergeLook.Bypass -> colors.removed
    }

private fun MergeLook.content(colors: OctavoColors): Color =
    when (this) {
        MergeLook.Clean, MergeLook.Bypass -> colors.background
        MergeLook.Allowed -> colors.text
        MergeLook.Blocked -> colors.subtle
    }

/**
 * マージのボタン。できないときも押せて、押すと理由を見せる。
 *
 * ルールを bypass できるときは、左に鍵を出す。ほかの人の PR では、レビューのボタンに場所を譲るため、アイコンだけにする。
 */
@Composable
internal fun MergeButton(
    pull: Pull,
    status: MergeStatus,
    merging: Merging,
    enabled: Boolean,
    onPerform: (PullAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val look = MergeLook.of(pull, status, merging)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clip(CircleShape)
                .background(look.container(colors))
                .border(1.5.dp, if (look == MergeLook.Allowed) colors.subtle else Color.Transparent, CircleShape),
    ) {
        if (status.canBypass) Lock(merging.isUnlocked, enabled, onToggle = { onPerform(PullAction.ToggleLock) })
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clickable(enabled = enabled, role = Role.Button) { onPerform(PullAction.PressMerge) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = "マージ"
                        if (look == MergeLook.Blocked) stateDescription = "できない"
                    }.heightIn(min = 42.dp)
                    .padding(
                        start =
                            if (status.canBypass) {
                                4.dp
                            } else if (pull.isMine) {
                                15.dp
                            } else {
                                13.dp
                            },
                        end = if (pull.isMine) 17.dp else 13.dp,
                    ).alpha(if (look == MergeLook.Blocked) 0.6f else 1f),
        ) {
            val content = look.content(colors)
            GlyphIcon(Glyph.Merge, null, size = 17.dp, tint = content, strokeWidth = 2.2f)
            if (pull.isMine) {
                Text("マージ", style = OctavoTheme.type.label.copy(fontSize = 13.5.sp), color = content)
            }
        }
    }
}

@Composable
private fun Lock(
    isUnlocked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .toggleable(isUnlocked, enabled = enabled, role = Role.Switch) { onToggle() }
                .width(42.dp)
                .heightIn(min = 42.dp)
                .padding(start = 4.dp),
    ) {
        GlyphIcon(
            if (isUnlocked) Glyph.Unlock else Glyph.Lock,
            "ルールを bypass する",
            size = 17.dp,
            tint = if (isUnlocked) colors.background else colors.text,
            strokeWidth = 2.2f,
        )
    }
}

/** 押し間違いを防ぐために、下のボタンの代わりに出す。もう一度押すと、マージする */
@Composable
internal fun MergeConfirmation(
    pull: Pull,
    merging: Merging,
    isChanging: Boolean,
    onPerform: (PullAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = pull.merge ?: return
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        GlyphButton(Glyph.Close, "マージをやめる", { onPerform(PullAction.LeaveMerge) }, size = 42.dp)
        val look = MergeLook.of(pull, status, merging)
        val onClick = { onPerform(PullAction.Merge) }
        val content: @Composable () -> Unit = {
            GlyphIcon(if (isChanging) Glyph.Running else Glyph.Merge, null, size = 17.dp, strokeWidth = 2.2f)
            // base の名前が長くても、マージの方法は残す
            Row {
                Text(
                    pull.base,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(" へ${status.method.label}", maxLines = 1)
            }
        }
        if (look == MergeLook.Allowed) {
            OutlinedPillButton(onClick, Modifier.weight(1f), enabled = !isChanging) { content() }
        } else {
            PillButton(
                onClick,
                Modifier.weight(1f),
                enabled = !isChanging,
                color = look.container(colors),
                contentColor = look.content(colors),
            ) { content() }
        }
    }
}

/** 履歴の残り方が変わるため、マージコミットを作らない方法は、名前を見せる */
private val MergeMethod?.label: String
    get() =
        when (this) {
            null, MergeMethod.Merge -> "マージ"
            MergeMethod.Squash -> " squash マージ"
            MergeMethod.Rebase -> " rebase マージ"
        }
