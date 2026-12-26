package dev.clomie.octavo.feature.run

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.elapsed
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.time.toClockText
import kotlin.time.Instant

/** 箱の見せ方 */
internal enum class BoxLook {
    Plain,

    /** 前後のつながりを目立たせている */
    Picked,

    /** 目立たせている箱と、つながっていない */
    Faded,
}

/** ジョブの箱。行を押すと、そのジョブのログを開く。長く押すと、前後のつながりを目立たせる */
@Composable
internal fun JobBoxView(
    box: JobBox,
    isOpen: Boolean,
    now: Instant,
    look: BoxLook,
    onOpen: (Job) -> Unit,
    onToggle: () -> Unit,
    onPick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val rows = if (isOpen) box.rows else box.mainRows
    val isPicked = look == BoxLook.Picked
    val edge = if (box.hasFailed) colors.removed else colors.line
    Column(
        Modifier
            .alpha(if (look == BoxLook.Faded) FADED_ALPHA else 1f)
            .clip(BoxShape)
            .background(colors.surface)
            .border(if (isPicked) 2.dp else 1.dp, if (isPicked) colors.mark else edge, BoxShape)
            .semantics { selected = isPicked },
    ) {
        if (box.title != null) {
            Text(
                box.title,
                Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                style = OctavoTheme.type.meta,
                color = colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HorizontalDivider(color = colors.line)
        }
        rows.forEach { row -> JobRowView(row, now, onOpen, onPick) }
        if (box.isLong) FoldRow(isOpen, box.rows.size - rows.size, onToggle, onPick)
    }
}

@Composable
private fun JobRowView(
    row: JobRow,
    now: Instant,
    onOpen: (Job) -> Unit,
    onPick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val look = row.state.look(colors)
    val hasRun = row.state != RunState.Skipped && row.state != RunState.Queued
    BoxRow("ログを開く", onClick = row.job?.let { job -> { onOpen(job) } }, onPick) {
        GlyphIcon(look.glyph, look.label, size = 13.dp, tint = look.color, strokeWidth = 3f)
        Text(
            row.name,
            Modifier.weight(1f),
            style = OctavoTheme.type.label,
            color = if (hasRun) colors.text else colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            row.job
                ?.elapsed(now)
                ?.toClockText()
                .orEmpty(),
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
        )
    }
}

/** 見せていない行の数。押すと、すべての行を見せるか、元に戻す */
@Composable
private fun FoldRow(
    isOpen: Boolean,
    hidden: Int,
    onToggle: () -> Unit,
    onPick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    BoxRow(clickLabel = null, onToggle, onPick) {
        GlyphIcon(if (isOpen) Glyph.Up else Glyph.Down, null, size = 13.dp, tint = colors.subtle, strokeWidth = 2.6f)
        Text(if (isOpen) "畳む" else "ほか $hidden", style = OctavoTheme.type.label, color = colors.subtle, maxLines = 1)
    }
}

/** 箱の中の 1 行。[onClick] が null なら、長く押すことだけができる */
@Composable
private fun BoxRow(
    clickLabel: String?,
    onClick: (() -> Unit)?,
    onPick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentPick by rememberUpdatedState(onPick)
    val press =
        if (onClick != null) {
            Modifier.combinedClickable(
                onClickLabel = clickLabel,
                role = Role.Button,
                onLongClickLabel = PICK_LABEL,
                onLongClick = onPick,
                onClick = onClick,
            )
        } else {
            Modifier
                .pointerInput(haptics) {
                    detectTapGestures(
                        onLongPress = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentPick()
                        },
                    )
                }.semantics {
                    onLongClick(PICK_LABEL) {
                        currentPick()
                        true
                    }
                }
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = press.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = 9.dp),
        content = content,
    )
}

private const val PICK_LABEL = "前後のジョブを目立たせる"

private const val FADED_ALPHA = 0.4f

private val BoxShape = RoundedCornerShape(8.dp)
