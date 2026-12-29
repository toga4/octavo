package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.visible
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.BranchName
import dev.clomie.octavo.core.code.BranchRow
import dev.clomie.octavo.core.design.CollapsingHeader
import dev.clomie.octavo.core.design.CollapsingHeaderState
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.MoreMenu
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ScreenTitle
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TitleBar
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.item.ItemMarks
import dev.clomie.octavo.core.platform.SharedLink
import kotlin.time.Instant

/** 題名・状態・ブランチと、タブ。[content] を下へ送ると畳む */
@Composable
internal fun PullHeader(
    header: CollapsingHeaderState,
    state: PullUiState,
    tabs: TabPagerState<PullTab>,
    /** 未解決の会話の数。まだ読んでいなければ null */
    unresolved: Int?,
    /** 今のタブの中を探す操作 */
    find: () -> FindControl?,
    shape: () -> HeaderShape,
    onBack: () -> Unit,
    /** 題名と本文を直す */
    onEdit: (EditableBody) -> Unit,
    onOpenRepository: () -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    onPerform: (PullAction) -> Unit,
    now: Instant,
    content: @Composable () -> Unit,
) {
    val pull = state.pull
    // 離れたタブへ移る間に、通り過ぎるタブのボタンを見せない
    val tab = tabs.target
    CollapsingHeader(
        header,
        bar = {
            val finder = find()
            if (finder?.finding?.isOpen == true) {
                FindBar(finder)
                return@CollapsingHeader
            }
            // 自分のコメントがどう直ったかは、自分の PR でだけ確かめる。ほかの人の PR へのコメントは、会話で追える
            val canRecheck = tab == PullTab.Diff && pull?.isMine == true
            TitleBar(
                state.ref,
                state.title,
                onBack,
                pull?.editableBody?.takeIf { tab != PullTab.Diff }?.let { { onEdit(it) } },
                onOpenRepository,
                onShare,
                showsTitle = header.isHeadingHidden,
                more = {
                    if (pull != null) MoreMenu(moreItems(pull, state, onPerform) { onOpenReview(pull.headCommit) })
                },
            ) {
                if (canRecheck) RecheckButton(onOpenRecheck)
                finder?.let { FindButton(it) }
            }
        },
        heading = { Heading(state, onCopy, onPerform, now) },
        tabs = {
            Column {
                val colors = OctavoTheme.colors
                TabStrip(
                    PullTab.entries.map {
                        it.toItem(unresolved ?: pull?.unresolvedThreads?.value, pull?.changedFiles, colors)
                    },
                    state = tabs,
                    modifier = Modifier.padding(horizontal = ScreenEdge),
                )
                HorizontalDivider(color = colors.line)
            }
        },
        shape = shape,
        isHeadingKnown = state.isHeadingKnown,
        content = content,
    )
}

private fun PullTab.toItem(
    unresolved: Int?,
    changedFiles: Int?,
    colors: OctavoColors,
): TabItem<PullTab> =
    when (this) {
        PullTab.Overview -> {
            TabItem(this, label, count = null)
        }

        PullTab.Diff -> {
            TabItem(this, label, changedFiles, reservesCount = true)
        }

        PullTab.Activity -> {
            val left = unresolved?.takeIf { it > 0 }
            TabItem(this, label, left, Glyph.Talk.takeIf { left != null }, colors.removed)
        }
    }

@Composable
private fun Heading(
    state: PullUiState,
    onCopy: (String) -> Unit,
    onPerform: (PullAction) -> Unit,
    now: Instant,
) = Column(Modifier.padding(horizontal = ScreenEdge)) {
    ScreenTitle(state.title ?: return@Column)
    val pull = state.pull
    if (pull == null) {
        // 状態とブランチは、読み終えてから見せる。タブが動かないように、行の高さは初めから空ける
        IdentityLine(Actor.Ghost, now, now, Modifier.visible(false)) {
            PullStateBadge(PullState.Open, changes = emptyList(), isChanging = false, onChange = {})
        }
        BranchRow(Modifier.visible(false)) { BranchName("main", OctavoTheme.colors.subtle) }
        return@Column
    }
    IdentityLine(pull.author, pull.createdAt, now, marks = { ItemMarks(pull.controls) }) {
        PullStateBadge(
            pull.state,
            if (pull.canUpdate) pull.state.changes else emptyList(),
            state.progress.isChanging,
            onChange = { onPerform(PullAction.ChangeState(it)) },
        )
    }
    BranchLine(pull, state, onCopy, onPerform)
}

@Composable
private fun RecheckButton(onClick: () -> Unit) =
    Text(
        "Recheck",
        style = OctavoTheme.type.body.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
        color = OctavoTheme.colors.subtle,
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 40.dp)
                .wrapContentHeight()
                .padding(horizontal = 10.dp),
    )
