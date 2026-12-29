package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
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
import dev.clomie.octavo.core.design.PillPadding
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Spinner
import dev.clomie.octavo.core.design.Text

/** マージのボタンの見た目。マージできるかを、文ではなく色で示す */
internal enum class MergeLook {
    /** マージでき、CI がすべて成功している */
    Clean,

    /** マージできるが、一部のチェックが失敗しているか、終わっていない */
    Allowed,

    Blocked,

    /** まだマージできないが、条件がそろったら GitHub がマージするように予約してある */
    Reserved,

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
                !status.isAllowed -> if (status.autoMerge?.isOn == true) Reserved else Blocked
                pull.checks.isClear -> Clean
                else -> Allowed
            }
    }
}

private fun MergeLook.container(colors: OctavoColors): Color =
    when (this) {
        MergeLook.Clean -> colors.added
        MergeLook.Allowed, MergeLook.Reserved -> Color.Transparent
        MergeLook.Blocked -> colors.surface
        MergeLook.Bypass -> colors.removed
    }

private fun MergeLook.content(colors: OctavoColors): Color =
    when (this) {
        MergeLook.Clean, MergeLook.Bypass -> colors.background
        MergeLook.Allowed -> colors.text
        MergeLook.Blocked -> colors.subtle
        MergeLook.Reserved -> colors.added
    }

private fun MergeLook.border(colors: OctavoColors): Color =
    when (this) {
        MergeLook.Allowed -> colors.subtle
        MergeLook.Reserved -> colors.added
        MergeLook.Clean, MergeLook.Blocked, MergeLook.Bypass -> Color.Transparent
    }

/** 色だけで示した状態を、読み上げでも伝える */
private val MergeLook.description: String?
    get() =
        when (this) {
            MergeLook.Blocked -> "Blocked"
            MergeLook.Reserved -> "Auto-merge enabled"
            MergeLook.Clean, MergeLook.Allowed, MergeLook.Bypass -> null
        }

/**
 * マージのボタン。できないときも押せて、押すと理由を見せる。
 *
 * ルールを bypass できるときは、左に鍵を出す。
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
                .border(1.5.dp, look.border(colors), CircleShape),
    ) {
        if (status.canBypass) Lock(merging.isUnlocked, enabled, onToggle = { onPerform(MergeAction.ToggleLock) })
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .weight(1f)
                    .clickable(enabled = enabled, role = Role.Button) { onPerform(MergeAction.Press) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Merge"
                        look.description?.let { stateDescription = it }
                    }.heightIn(min = 42.dp)
                    .padding(
                        start = if (status.canBypass) 4.dp else 15.dp,
                        end = 17.dp,
                    ).alpha(if (look == MergeLook.Blocked) 0.6f else 1f),
        ) {
            val content = look.content(colors)
            val glyph = if (look == MergeLook.Reserved) Glyph.Clock else Glyph.Merge
            GlyphIcon(glyph, null, size = 17.dp, tint = content, strokeWidth = 2.2f)
            Text("Merge", style = OctavoTheme.type.label.copy(fontSize = 13.5.sp), color = content)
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
            "Bypass rules",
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
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = ScreenEdge, vertical = 8.dp),
    ) {
        GlyphButton(Glyph.Close, "Cancel merge", { onPerform(MergeAction.Leave) }, size = 42.dp)
        ConfirmButton(pull, status, merging, isChanging, onPerform, Modifier.weight(1f))
    }
}

/** マージするボタン。選べる方法が 2 つ以上あれば、右端に「∨」を出す */
@Composable
private fun ConfirmButton(
    pull: Pull,
    status: MergeStatus,
    merging: Merging,
    isChanging: Boolean,
    onPerform: (PullAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val look = MergeLook.of(pull, status, merging)
    val method = merging.methodFor(status)
    val hasChoices = status.methods.size > 1 && !isChanging
    // 文を真ん中に置くために、「∨」の反対側にも同じ幅を空ける
    val padding = if (hasChoices) MenuWidth else PillPadding
    Box(modifier) {
        val onClick = { onPerform(MergeAction.Merge) }
        val content: @Composable () -> Unit = {
            if (isChanging) {
                Spinner(description = "Merging", size = 17.dp, tint = LocalContentColor.current)
            } else {
                GlyphIcon(Glyph.Merge, null, size = 17.dp, strokeWidth = 2.2f)
            }
            // 1 行に収まらなければ、base の名前を次の行に送り、マージの方法と行き先の両方を見せる
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                Text(method.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pull.mergeTarget, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (look == MergeLook.Allowed) {
            OutlinedPillButton(onClick, Modifier.fillMaxWidth(), enabled = !isChanging, padding) { content() }
        } else {
            PillButton(
                onClick,
                Modifier.fillMaxWidth(),
                enabled = !isChanging,
                color = look.container(colors),
                contentColor = look.content(colors),
                contentPadding = padding,
            ) { content() }
        }
        if (hasChoices) {
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(1.dp, 42.dp).background(look.content(colors).copy(alpha = 0.3f)))
                MergeMethodMenu(
                    status.methods,
                    method,
                    onSelect = { onPerform(MergeAction.ChooseMethod(it)) },
                    tint = look.content(colors),
                )
            }
        }
    }
}

/** 何を、どこにマージするか。stack では、下にある PR もまとめてマージする */
private val Pull.mergeTarget: String
    get() {
        val count = stack?.downstack.orEmpty().size + 1
        return if (count == 1) "into $mergeBase" else "$count pull requests into $mergeBase"
    }

/** 「∨」と、区切りの線の幅 */
private val MenuWidth = 43.dp
