package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.TextSelectionArea
import dev.clomie.octavo.core.design.FoldMark
import dev.clomie.octavo.core.design.OctavoTheme
import kotlinx.coroutines.CoroutineDispatcher

/**
 * 本文の中でできる操作と、画面を開いている間の記録。一覧の項目の外で作る。
 *
 * [onReload] は、期限の切れた画像の URL を取り直すために、本文を読み直す。
 */
@Stable
class MarkdownActions private constructor(
    val onCopy: (String) -> Unit,
    internal val diagramRenderer: DiagramRenderer?,
    private val records: MarkdownRecords,
    /** 本文の中を探す計算を動かす所 */
    internal val computation: CoroutineDispatcher,
    /** チェックボックスを番号で切り替える。null なら、本文を変えられない */
    internal val onToggleTask: ((Int) -> Unit)?,
    /** 変更の提案を取り込むボタン。取り込めない所では null */
    internal val suggestionButton: (@Composable (MarkdownBlock.Suggestion) -> Unit)? = null,
    /** 本文の中の検索。探せない所では null */
    internal val find: MarkdownFind? = null,
    /** 本文の見出しへの移動。見出しへ移れない所では null */
    internal val jump: HeadingJump? = null,
) {
    constructor(
        onCopy: (String) -> Unit,
        onReload: () -> Unit,
        renderers: MarkdownRenderers,
    ) : this(
        onCopy,
        renderers.diagram,
        MarkdownRecords(onReload, renderers),
        renderers.computation,
        onToggleTask = null,
    )

    internal val images get() = records.images
    internal val diagrams get() = records.diagrams
    internal val formulas get() = records.formulas
    internal val references get() = records.references
    internal val viewer get() = records.viewer

    /** 1 つの本文を変える操作を足す */
    internal fun withChanges(
        onToggle: ((Int) -> Unit)?,
        suggestionButton: (@Composable (MarkdownBlock.Suggestion) -> Unit)?,
    ) = MarkdownActions(onCopy, diagramRenderer, records, computation, onToggle, suggestionButton, find, jump)

    /** 本文の中を探せるようにする */
    internal fun with(find: MarkdownFind) =
        MarkdownActions(onCopy, diagramRenderer, records, computation, onToggleTask, suggestionButton, find, jump)

    /** 本文の見出しへ移れるようにする */
    fun with(jump: HeadingJump) =
        MarkdownActions(onCopy, diagramRenderer, records, computation, onToggleTask, suggestionButton, find, jump)

    /** 図を描けず、元の文をコードとして見せる */
    internal fun showsSource(diagram: MarkdownBlock.Diagram): Boolean =
        diagramRenderer == null || diagrams[diagram.code.source] == DiagramResult.Failed

    /** 利用者が画面を読み直したときに、読めなかった画像と、描けなかった図と数式と、参照した Issue と PR をもう一度読む */
    fun retry() = records.retry()
}

/** 画面を開いている間の記録 */
private class MarkdownRecords(
    onReload: () -> Unit,
    renderers: MarkdownRenderers,
) {
    val images = ImageRecords(onReload)

    /** 図の文ごとの結果。一覧の項目に戻ったときに、描き終わる前から同じ高さで場所を空ける */
    val diagrams = mutableStateMapOf<String, DiagramResult>()
    val formulas = FormulaRecords(renderers.formula)
    val references = ReferenceRecords(renderers.references)
    val viewer = renderers.viewer

    fun retry() {
        images.retry()
        val _ = diagrams.values.removeAll { it == DiagramResult.Failed }
        formulas.retry()
        references.retry()
    }
}

/**
 * [readMarkdown] で読んだ文書を、GitHub の Web と同じ構造で見せる。長押しで、段落やコードをまたいで文字を選べる。
 *
 * [onToggleTask] は、押したチェックボックスの番号を受け取る。null なら、チェックボックスを押せない。
 * [suggestionButton] は、変更の提案の下に置く、取り込むボタンである。
 */
@Composable
fun MarkdownView(
    blocks: List<MarkdownBlock>,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    onToggleTask: ((Int) -> Unit)? = null,
    suggestionButton: (@Composable (MarkdownBlock.Suggestion) -> Unit)? = null,
) {
    val bodyActions =
        remember(actions, onToggleTask, suggestionButton) { actions.withChanges(onToggleTask, suggestionButton) }
    LoadReferences(blocks, actions.references)
    BodyLinks(blocks, bodyActions) {
        SelectableBlocks(blocks, bodyActions, modifier)
    }
}

/** 本文か脚注の [blocks] を、その中だけをまとめて選べるように見せる */
@Composable
internal fun SelectableBlocks(
    blocks: List<MarkdownBlock>,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val selection = remember { SelectionState() }
    ClearedByTaps(selection)
    TextSelectionArea(selection, actions.onCopy, modifier) {
        Blocks(blocks, OctavoTheme.type.body.copy(lineHeight = 21.sp), actions)
    }
}

@Composable
internal fun Blocks(
    blocks: List<MarkdownBlock>,
    style: TextStyle,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    spacing: Dp = 7.dp,
) {
    val lead = LocalBodyLead.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        blocks.forEachIndexed { index, block ->
            Lead(if (index == 0) lead else lead.next(spacing.toBreak())) { Block(block, style, actions) }
        }
    }
}

/** 間を空けて並べた文は、貼った先でも間を空ける */
internal fun Dp.toBreak(): String = if (this > 0.dp) PARAGRAPH_BREAK else "\n"

@Composable
private fun Block(
    block: MarkdownBlock,
    style: TextStyle,
    actions: MarkdownActions,
) {
    when (block) {
        is MarkdownBlock.Heading -> Heading(block, actions)
        is MarkdownBlock.Paragraph -> Paragraph(block, style, actions)
        is MarkdownBlock.Items -> Items(block, style, actions)
        is MarkdownBlock.Diagram -> DiagramBlock(block, actions)
        is MarkdownBlock.Equation -> EquationBlock(block, style, actions)
        is MarkdownBlock.Images -> ImagesBlock(block, actions)
        is MarkdownBlock.Table -> TableBlock(block, actions)
        is MarkdownBlock.Quote -> Quote(block, style, actions)
        is MarkdownBlock.Alert -> AlertBlock(block, style, actions)
        is MarkdownBlock.Details -> DetailsBlock(block, style, actions)
        is MarkdownBlock.Code -> CodeBlock(block, actions)
        is MarkdownBlock.Footnotes -> Footnotes(block, style, actions)
        MarkdownBlock.Divider -> HorizontalDivider(Modifier.padding(vertical = 5.dp), color = OctavoTheme.colors.line)
    }
}

@Composable
private fun Heading(
    heading: MarkdownBlock.Heading,
    actions: MarkdownActions,
) {
    val type = OctavoTheme.type
    val modifier = Modifier.showSought(actions.jump, heading)
    if (heading.level <= 2) {
        Column(modifier.padding(top = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Spans(heading.text, type.heading.copy(fontSize = 15.5.sp, lineHeight = 22.sp), actions)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    } else {
        Spans(heading.text, type.heading.copy(fontSize = 13.5.sp), actions, modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Paragraph(
    paragraph: MarkdownBlock.Paragraph,
    style: TextStyle,
    actions: MarkdownActions,
) {
    when (paragraph.alignment) {
        MarkdownAlignment.Start -> {
            Spans(paragraph.text, style, actions)
        }

        MarkdownAlignment.Center -> {
            Spans(
                paragraph.text,
                style.copy(textAlign = TextAlign.Center),
                actions,
                Modifier.fillMaxWidth(),
            )
        }

        MarkdownAlignment.End -> {
            Spans(paragraph.text, style.copy(textAlign = TextAlign.End), actions, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Quote(
    quote: MarkdownBlock.Quote,
    style: TextStyle,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    Blocks(quote.content, style.copy(color = colors.subtle), actions, Modifier.besideBar(colors.line))
}

/** 左に縦の線を引き、その右に中身を置く */
internal fun Modifier.besideBar(color: Color) =
    drawBehind { drawRect(color, Offset.Zero, Size(3.dp.toPx(), size.height)) }.padding(start = 12.dp)

/** 見出しの行のどこを押しても、開いて閉じる */
@Composable
private fun DetailsBlock(
    details: MarkdownBlock.Details,
    style: TextStyle,
    actions: MarkdownActions,
) {
    var isOpen by rememberSaveable { mutableStateOf(details.isOpen) }
    OpenForFound(actions.find, isInside = { place -> place.folds.any { it === details } }, onOpen = { isOpen = true })
    OpenForHeading(actions.jump, details.content, onOpen = { isOpen = true })
    Column {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { isOpen = !isOpen }
                    .semantics { stateDescription = if (isOpen) "Expanded" else "Collapsed" }
                    .heightIn(min = 34.dp),
        ) {
            FoldMark(isOpen)
            Spans(details.summary, style.copy(fontWeight = FontWeight.SemiBold), actions)
        }
        if (isOpen) {
            Lead(LocalBodyLead.current.next(PARAGRAPH_BREAK)) {
                Blocks(details.content, style, actions, Modifier.padding(start = 19.dp))
            }
        }
    }
}

@Composable
private fun Footnotes(
    footnotes: MarkdownBlock.Footnotes,
    style: TextStyle,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        HorizontalDivider(color = colors.line)
        Items(
            MarkdownBlock.Items(footnotes.notes),
            style.copy(fontSize = 11.5.sp, lineHeight = 18.sp, color = colors.subtle),
            actions,
        )
    }
}
