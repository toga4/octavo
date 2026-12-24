package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.ReviewerAvatar
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.time.toShortText
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Instant

/** 概要から移る先 */
interface PullNavigation {
    fun back()

    fun openDiff()

    fun openInBrowser(url: String)

    fun copyText(text: String)
}

@Composable
fun PullRoute(
    viewModel: PullViewModel,
    navigation: PullNavigation,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    PullScreen(state, navigation, { viewModel.refresh(byUser = true) }, viewModel::perform, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullScreen(
    state: PullUiState,
    navigation: PullNavigation,
    onRefresh: () -> Unit,
    onPerform: (PullAction) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val pull = state.pull
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "戻る", navigation::back, glyphSize = 19.dp)
            Text(
                "${state.ref.owner}/${state.ref.repo} #${state.ref.number}",
                style = OctavoTheme.type.body.copy(fontSize = 12.5.sp),
                color = OctavoTheme.colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            GlyphButton(Glyph.External, "ブラウザで開く", { navigation.openInBrowser(state.ref.url) }, glyphSize = 17.dp)
        }
        if (state.error != null) ErrorRow(state.error, onRefresh)
        PullToRefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            ) {
                if (pull != null) Content(pull, state.isChanging, navigation, onPerform, now)
            }
        }
        if (pull != null) {
            HorizontalDivider(color = OctavoTheme.colors.line)
            BottomBar(pull, state.isChanging, navigation::openDiff, onPerform)
        }
    }
}

@Composable
private fun Content(
    pull: Pull,
    isChanging: Boolean,
    navigation: PullNavigation,
    onPerform: (PullAction) -> Unit,
    now: Instant,
) {
    Column {
        Text(pull.title, style = OctavoTheme.type.title)
        IdentityLine(pull, isChanging, onPerform, now)
        BranchLine(pull, navigation::copyText)
        ChecksLine(pull) { navigation.openInBrowser("${pull.ref.url}/checks") }
        HorizontalDivider(color = OctavoTheme.colors.line)
        PeopleLine(pull, navigation, now)
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (pull.labels.isNotEmpty()) {
            LabelsLine(pull.labels)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        MarkdownView(pull.body, Modifier.padding(top = 10.dp, bottom = 14.dp))
    }
}

/** 状態・作成者・作成した時刻 */
@Composable
private fun IdentityLine(
    pull: Pull,
    isChanging: Boolean,
    onPerform: (PullAction) -> Unit,
    now: Instant,
) {
    val type = OctavoTheme.type
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 4.dp),
    ) {
        StateBadge(pull, isChanging, onPerform)
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Avatar(pull.author)
            Text(pull.author.name, style = type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            "${(now - pull.createdAt).toShortText()}前",
            style = type.label.copy(fontWeight = FontWeight.Normal),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
        )
    }
}

/** マージの向きと、変更の量 */
@Composable
private fun BranchLine(
    pull: Pull,
    onCopy: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    val count = OctavoTheme.type.code(12.sp, FontWeight.Medium)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 7.dp),
    ) {
        // 長い名前どうしは、残りの幅を分け合って末尾を省く
        BranchName(pull.base, colors.subtle, Modifier.weight(1f, fill = false))
        GlyphIcon(Glyph.Into, "へマージ", size = 13.dp, tint = colors.subtle, strokeWidth = 2.4f)
        BranchName(
            pull.head,
            colors.keyword,
            Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = "ブランチ名をコピー", role = Role.Button) { onCopy(pull.head) },
        ) { GlyphIcon(Glyph.Copy, null, size = 12.dp, tint = colors.keyword, strokeWidth = 2.2f) }
        Row(Modifier.padding(start = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("+${pull.additions}", style = count, color = colors.added, maxLines = 1)
            Text("−${pull.deletions}", style = count, color = colors.removed, maxLines = 1)
        }
        ChangeRatio(pull.additions, pull.deletions)
    }
}

@Composable
private fun BranchName(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .background(OctavoTheme.colors.surface, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            name,
            style = OctavoTheme.type.metaCode,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing()
    }
}

/** 追加と削除の割合を、5 個の四角の色で示す */
@Composable
private fun ChangeRatio(
    additions: Int,
    deletions: Int,
) {
    val colors = OctavoTheme.colors
    val (added, removed) = changeSquares(additions, deletions)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(CHANGE_SQUARES) { index ->
            val color =
                when {
                    index < added -> colors.added
                    index < added + removed -> colors.removed
                    else -> colors.line
                }
            Box(Modifier.size(6.dp).background(color, RoundedCornerShape(1.5.dp)))
        }
    }
}

/** 追加と削除の四角の数。少しでもある側には 1 個以上を割り当てる */
internal fun changeSquares(
    additions: Int,
    deletions: Int,
): Pair<Int, Int> {
    val total = additions + deletions
    // 変更が 5 行より少なければ、1 行を 1 個で示す
    if (total <= CHANGE_SQUARES) return Pair(additions, deletions)
    val least = if (additions > 0) 1 else 0
    val most = if (deletions > 0) CHANGE_SQUARES - 1 else CHANGE_SQUARES
    val added = (additions.toFloat() / total * CHANGE_SQUARES).roundToInt().coerceIn(least, most)
    return Pair(added, CHANGE_SQUARES - added)
}

/** GitHub と同じ表記の状態。押すと、変えられる先を選べる */
@Composable
private fun StateBadge(
    pull: Pull,
    isChanging: Boolean,
    onPerform: (PullAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    val actions = if (pull.canChangeState) pull.state.actions else emptyList()
    var isOpen by remember { mutableStateOf(false) }
    val content = if (pull.state == PullState.Draft) colors.text else colors.background
    Box {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(pull.state.color(colors))
                    .clickable(
                        enabled = actions.isNotEmpty() && !isChanging,
                        onClickLabel = "状態を変える",
                        role = Role.DropdownList,
                    ) { isOpen = true }
                    .heightIn(min = 30.dp)
                    .padding(start = 10.dp, end = if (actions.isEmpty()) 12.dp else 8.dp),
        ) {
            GlyphIcon(pull.state.glyph, null, size = 14.dp, tint = content, strokeWidth = 2.4f)
            Text(pull.state.name, style = OctavoTheme.type.label, color = content)
            if (actions.isNotEmpty()) {
                GlyphIcon(
                    if (isChanging) Glyph.Running else Glyph.Down,
                    contentDescription = null,
                    size = 12.dp,
                    tint = content,
                    strokeWidth = 3f,
                )
            }
        }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = colors.raised,
        ) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label, style = OctavoTheme.type.label.copy(fontSize = 13.sp)) },
                    leadingIcon = { GlyphIcon(action.glyph, null, tint = action.color(colors), strokeWidth = 2.2f) },
                    onClick = {
                        isOpen = false
                        onPerform(action)
                    },
                )
            }
        }
    }
}

private val PullState.glyph: Glyph
    get() =
        when (this) {
            PullState.Draft -> Glyph.Draft
            PullState.Open -> Glyph.Open
            PullState.Merged -> Glyph.Merge
            PullState.Closed -> Glyph.Close
        }

private fun PullState.color(colors: OctavoColors): Color =
    when (this) {
        PullState.Draft -> colors.line
        PullState.Open -> colors.added
        PullState.Merged -> colors.type
        PullState.Closed -> colors.removed
    }

private val PullAction.label: String
    get() =
        when (this) {
            PullAction.Ready -> "Ready"
            PullAction.ConvertToDraft -> "Convert to draft"
            PullAction.Close -> "Close"
            PullAction.Reopen -> "Reopen"
        }

private val PullAction.glyph: Glyph
    get() =
        when (this) {
            PullAction.Ready, PullAction.Reopen -> Glyph.Open
            PullAction.ConvertToDraft -> Glyph.Draft
            PullAction.Close -> Glyph.Close
        }

private fun PullAction.color(colors: OctavoColors): Color =
    when (this) {
        PullAction.Ready, PullAction.Reopen -> colors.added
        PullAction.ConvertToDraft -> colors.subtle
        PullAction.Close -> colors.removed
    }

/** 左のアイコンの色は、赤がマージを止めているもの、緑が満たしたもの、灰色がマージに関係しないもの */
@Composable
private fun ChecksLine(
    pull: Pull,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    val checks = pull.checks
    val tint =
        when {
            checks.isBlocking -> colors.removed
            checks.failed.isEmpty() && checks.running == 0 && checks.passed > 0 -> colors.added
            else -> colors.subtle
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 35.dp)
                .semantics(mergeDescendants = true) { contentDescription = "CI" },
    ) {
        GlyphIcon(Glyph.Passed, null, tint = tint)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            checks.failed.take(MAX_FAILED).forEach { name ->
                val color = if (checks.isBlocking) colors.removed else colors.subtle
                IconAndText(
                    Glyph.Close,
                    name,
                    color,
                    type.body.copy(fontWeight = FontWeight.SemiBold),
                    11.dp,
                    3.5f,
                    Modifier.weight(1f, fill = false),
                )
            }
            if (checks.failed.size > MAX_FAILED) {
                Text("他 ${checks.failed.size - MAX_FAILED}", style = type.body, color = colors.subtle, maxLines = 1)
            }
        }
        val count = type.body.copy(fontSize = 12.sp)
        if (checks.running > 0) IconAndText(Glyph.Running, "${checks.running}", colors.subtle, count, 11.dp, 3f)
        if (checks.passed > 0) {
            IconAndText(Glyph.Check, "${checks.passed}", colors.subtle, count, 12.dp, 3.5f, iconTint = colors.added)
        }
    }
}

@Composable
private fun IconAndText(
    glyph: Glyph,
    text: String,
    color: Color,
    style: TextStyle,
    size: Dp,
    strokeWidth: Float,
    modifier: Modifier = Modifier,
    iconTint: Color = color,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        GlyphIcon(glyph, null, size = size, tint = iconTint, strokeWidth = strokeWidth)
        Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** レビュアー・未解決の会話・コミットを 1 行で見せる */
@Composable
private fun PeopleLine(
    pull: Pull,
    navigation: PullNavigation,
    now: Instant,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        val reviewTint =
            when (pull.isReviewSatisfied) {
                true -> colors.added
                false -> colors.removed
                null -> colors.subtle
            }
        GlyphIcon(Glyph.Person, "レビュアー", tint = reviewTint)
        Row(Modifier.padding(start = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            pull.reviewers.take(MAX_REVIEWERS).forEach { ReviewerAvatar(it, size = 20.dp) }
        }
        Spacer(Modifier.weight(1f))
        LinkCell("未解決の会話", { navigation.openInBrowser(pull.ref.url) }) {
            GlyphIcon(Glyph.Talk, null, tint = if (pull.unresolvedThreads > 0) colors.removed else colors.added)
            Text("${pull.unresolvedThreads}", style = type.body.copy(fontWeight = FontWeight.SemiBold))
        }
        LinkCell("コミット", { navigation.openInBrowser("${pull.ref.url}/commits") }) {
            GlyphIcon(Glyph.Commit, null, tint = colors.subtle)
            Text("${pull.commits}", style = type.body.copy(fontWeight = FontWeight.SemiBold))
            if (pull.committedAt != null) {
                Text(
                    (now - pull.committedAt).toShortText(),
                    style = type.body.copy(fontSize = 12.sp),
                    color = colors.subtle,
                )
            }
        }
    }
}

@Composable
private fun LinkCell(
    description: String,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
        modifier =
            Modifier
                .clickable(onClickLabel = description, onClick = onClick)
                .heightIn(min = 38.dp)
                .padding(start = 13.dp),
    )
}

@Composable
private fun LabelsLine(labels: List<String>) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 35.dp).padding(vertical = 6.dp),
    ) {
        GlyphIcon(Glyph.Tag, "ラベル", tint = colors.subtle)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            labels.forEach { label ->
                Text(
                    label,
                    style = OctavoTheme.type.body.copy(fontSize = 12.sp),
                    modifier =
                        Modifier
                            .background(colors.raised, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun BottomBar(
    pull: Pull,
    isChanging: Boolean,
    onOpenDiff: () -> Unit,
    onPerform: (PullAction) -> Unit,
) {
    val next =
        when (pull.state) {
            PullState.Draft -> PullAction.Ready
            PullState.Closed -> PullAction.Reopen
            PullState.Open, PullState.Merged -> null
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (next != null && pull.canChangeState) {
            OutlinedPillButton(onClick = { onPerform(next) }, enabled = !isChanging) {
                GlyphIcon(next.glyph, null, strokeWidth = 2.2f)
                Text(next.label)
            }
        }
        PillButton(onClick = onOpenDiff, modifier = Modifier.weight(1f)) {
            Text("差分")
            Text("${pull.changedFiles}", style = OctavoTheme.type.code(12.sp, FontWeight.Medium))
        }
    }
}

private const val CHANGE_SQUARES = 5
private const val MAX_FAILED = 2
private const val MAX_REVIEWERS = 6
