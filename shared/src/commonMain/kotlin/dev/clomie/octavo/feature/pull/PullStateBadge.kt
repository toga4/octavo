package dev.clomie.octavo.feature.pull

import androidx.compose.runtime.Composable
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateBadge
import dev.clomie.octavo.core.design.StateChoice
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.badgeColor
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.PullState

/** GitHub と同じ表記の状態。押すと、変えられる先を選べる */
@Composable
internal fun PullStateBadge(
    pull: Pull,
    isChanging: Boolean,
    onChange: (PullChange) -> Unit,
) {
    val colors = OctavoTheme.colors
    val changes = if (pull.canUpdate) pull.state.changes else emptyList()
    StateBadge(
        look = StateLook(pull.state.name, pull.state.glyph, pull.state.color(colors)),
        background = pull.state.badgeColor(colors),
        contentColor = if (pull.state == PullState.Draft) colors.text else colors.background,
        // 変更のアイコンと色は、変えた後の状態と同じにする
        choices = changes.map { StateChoice(it, StateLook(it.label, it.glyph, it.resultState.color(colors))) },
        isChanging = isChanging,
        onChange = onChange,
    )
}

internal val PullChange.label: String
    get() =
        when (this) {
            PullChange.Ready -> "Ready for review"
            PullChange.ConvertToDraft -> "Convert to draft"
            PullChange.Close -> "Close"
            PullChange.Reopen -> "Reopen"
        }

/** 変更の後の PR の状態 */
private val PullChange.resultState: PullState
    get() =
        when (this) {
            PullChange.Ready, PullChange.Reopen -> PullState.Open
            PullChange.ConvertToDraft -> PullState.Draft
            PullChange.Close -> PullState.Closed
        }

internal val PullChange.glyph: Glyph get() = resultState.glyph
