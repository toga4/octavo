package dev.clomie.octavo.feature.pull

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.reference.RelatedLine
import dev.clomie.octavo.core.relation.MoreLine
import dev.clomie.octavo.core.relation.PullStateIcon
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.relation.RelatedPullNode
import kotlinx.serialization.Serializable

/** 前の PR のブランチに、次の PR を重ねた並び (stacked PR) */
data class PullStack(
    /** 一番下の PR のマージ先。GitHub は、上にある PR のルールも、このブランチで決める */
    val base: String,
    /** この PR の位置。一番下が 1 になる */
    val position: Int,
    /** 下から順の PR。マージしたものも残る */
    val pulls: List<StackedPull>,
) {
    /** この PR をマージすると、GitHub が先にマージする、下にある PR */
    val downstack: List<StackedPull>
        get() = pulls.filter { it.position < position && it.pull.state in setOf(PullState.Open, PullState.Draft) }
}

data class StackedPull(
    val position: Int,
    val pull: RelatedPull,
    /** マージできるか。GitHub の答えが出ていなければ null */
    val canMerge: Boolean?,
)

/** stack の PR を、上にあるものから並べる。多ければ、この PR の前後だけを見せ、残りは押すと開く */
@Composable
internal fun StackLines(
    stack: PullStack,
    current: PullRequestRef,
    onOpen: (PullRequestRef) -> Unit,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val pulls = stack.pulls.sortedByDescending { it.position }
    val shown = if (isOpen || pulls.size <= MAX_LINES + 1) pulls else pulls.around(stack.position)
    shown.forEach { (position, pull) ->
        val isCurrent = position == stack.position
        val style = OctavoTheme.type.body
        RelatedLine(
            pull.title,
            pull.ref,
            current,
            onClick = if (isCurrent) null else ({ onOpen(pull.ref) }),
            style = if (isCurrent) style.copy(fontWeight = FontWeight.SemiBold) else style,
            relation = "Stack $position",
        ) { PullStateIcon(pull.state, pull.state.name) }
    }
    if (shown.size < pulls.size) MoreLine(pulls.size - shown.size, onClick = { isOpen = true })
}

private fun List<StackedPull>.around(position: Int): List<StackedPull> {
    val start = (indexOfFirst { it.position == position } - 1).coerceIn(0, size - MAX_LINES)
    return subList(start, start + MAX_LINES)
}

private const val MAX_LINES = 3

/** GraphQL の `stack`。問い合わせには [FIELDS] を使う */
@Serializable
internal class StackNode(
    val baseRefName: String,
    private val entries: Nodes<EntryNode>? = null,
) {
    fun toStack(position: Int) =
        PullStack(baseRefName, position, entries?.firstPage().orEmpty().mapNotNull { it.toStacked() })

    /** 見る権限の無い PR では、[pullRequest] が null になる */
    @Serializable
    class EntryNode(
        private val position: Int,
        private val pullRequest: RelatedPullNode? = null,
        private val merging: MergingNode? = null,
    ) {
        fun toStacked(): StackedPull? {
            val pull = pullRequest?.toRelated() ?: return null
            val canMerge = merging?.let { mergeableIn(it.mergeStateStatus) }
            // GitHub は、下書きのままでも、マージできる状態を返す
            return StackedPull(position, pull, canMerge = if (pull.state == PullState.Draft) false else canMerge)
        }
    }

    @Serializable
    class MergingNode(
        val mergeStateStatus: String,
    )

    @Serializable
    class PositionNode(
        val position: Int,
    )

    companion object {
        const val FIELDS =
            "stackEntry { position } stack { baseRefName entries(first: 100) { ${Nodes.PAGE_INFO} nodes { " +
                "position pullRequest { ${RelatedPullNode.FIELDS} } merging: pullRequest { mergeStateStatus } } } }"
    }
}
