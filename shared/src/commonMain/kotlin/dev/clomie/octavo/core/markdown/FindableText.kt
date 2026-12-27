package dev.clomie.octavo.core.markdown

import androidx.compose.ui.text.buildAnnotatedString
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.find.Hit
import dev.clomie.octavo.core.find.occurrencesOf
import dev.clomie.octavo.core.formula.FormulaResult

/** 中を探せる本文。画面に並ぶ順に渡す */
class FindableItem(
    /** 一覧の項目の key */
    internal val key: Any,
    internal val bodies: List<List<MarkdownBlock>>,
) {
    /** 描く側は、文が同じ実体かどうかで見分ける。そのため、同じ中身でも、読み直した本文とは区別する */
    override fun equals(other: Any?) =
        other is FindableItem &&
            key == other.key &&
            bodies.size == other.bodies.size &&
            bodies.zip(other.bodies).all { (mine, others) -> mine === others }

    override fun hashCode() = key.hashCode()
}

/** 画面に見えている、1 つの文か、コードの 1 行 */
internal class FindableText(
    val place: MarkdownPlace,
    private val text: String,
) {
    fun search(word: String): List<Hit<MarkdownPlace>> = text.occurrencesOf(word).map { Hit(place, it) }

    /** [other] も、同じ実体の文を同じ文字で見せている */
    fun isSameAs(other: FindableText) = place == other.place && place.spans === other.place.spans && text == other.text
}

/** 見えている文を、画面に並ぶ順に集める。閉じている折りたたみの中も含む */
internal fun List<FindableItem>.texts(
    actions: MarkdownActions,
    colors: OctavoColors,
): List<FindableText> =
    flatMap { item ->
        TextCollector(item.key, actions, colors).apply { item.bodies.forEach { add(it, emptyList()) } }.texts
    }

private class TextCollector(
    private val item: Any,
    private val actions: MarkdownActions,
    private val colors: OctavoColors,
) {
    val texts = mutableListOf<FindableText>()
    private var count = 0

    fun add(
        blocks: List<MarkdownBlock>,
        folds: List<MarkdownBlock.Details>,
    ) {
        for (block in blocks) add(block, folds)
    }

    private fun add(
        block: MarkdownBlock,
        folds: List<MarkdownBlock.Details>,
    ) {
        when (block) {
            is MarkdownBlock.Heading -> {
                addText(block.text, folds)
            }

            is MarkdownBlock.Paragraph -> {
                addText(block.text, folds)
            }

            is MarkdownBlock.Details -> {
                addText(block.summary, folds)
            }

            is MarkdownBlock.Code -> {
                addCode(block, folds)
            }

            is MarkdownBlock.Diagram -> {
                addCode(block.code, folds, isShown = actions.showsSource(block))
            }

            is MarkdownBlock.Equation -> {
                addCode(block.code, folds, isShown = actions.formulas[block.formula] == FormulaResult.Failed)
            }

            is MarkdownBlock.Items,
            is MarkdownBlock.Footnotes,
            is MarkdownBlock.Table,
            is MarkdownBlock.Quote,
            is MarkdownBlock.Alert,
            is MarkdownBlock.Images,
            MarkdownBlock.Divider,
            -> {}
        }
        val inner = if (block is MarkdownBlock.Details) folds + block else folds
        for (content in block.nested()) add(content, inner)
    }

    /** 図や数式として描いている間も番号を進め、描けなかったと分かった後に、続く文の番号を変えない */
    private fun addCode(
        code: MarkdownBlock.Code,
        folds: List<MarkdownBlock.Details>,
        isShown: Boolean = true,
    ) {
        if (code.title.isNotEmpty()) addText(code.title, folds, isShown)
        for (line in code.lines) addText(line.text, folds, isShown)
    }

    private fun addText(
        spans: List<MarkdownSpan>,
        folds: List<MarkdownBlock.Details>,
        isShown: Boolean = true,
    ) {
        val place = MarkdownPlace(item, count++, spans, folds)
        if (!isShown) return
        val text = buildAnnotatedString { append(spans.shownWith(actions, colors), colors, code = null) }
        texts += FindableText(place, text.visibleText().text)
    }
}
