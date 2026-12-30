package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import dev.clomie.octavo.core.code.leadBy

/**
 * 選んだ文字をつなぐときに、次に描く文の前に置く文字。
 *
 * 区切りと行頭の印は、文を囲むまとまりで決まる。段落・表・コードのように、いろいろな部品が文を描くため、引数では渡さない。
 */
internal data class BodyLead(
    /** 前の文との区切り */
    val separator: String = "\n",
    /** 行頭の点や番号。画面では文字として選べない */
    val marker: String = "",
    /** 入れ子の箇条書きの字下げ */
    val indent: String = "",
) {
    /** 同じまとまりの中で、[separator] を挟んで続く文の前に置く文字 */
    fun next(separator: String) = copy(separator = separator, marker = "")
}

internal val LocalBodyLead = staticCompositionLocalOf { BodyLead() }

/** [content] の初めの文の前に、[lead] を置く */
@Composable
internal fun Lead(
    lead: BodyLead,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalBodyLead provides lead, content = content)

/** コピーするときに [LocalBodyLead] を前に置く印を付ける */
@Composable
internal fun AnnotatedString.withLead(): AnnotatedString {
    val lead = LocalBodyLead.current
    return remember(this, lead) { leadBy(lead.separator, lead.marker) }
}

/** 段落の間を空ける区切り */
internal const val PARAGRAPH_BREAK = "\n\n"

/** 箇条書きの項目の、行頭の点や番号。貼った先で Markdown として読める形にする */
internal fun MarkdownBlock.Marker.toText(): String =
    when (this) {
        MarkdownBlock.Marker.Bullet -> BULLET
        is MarkdownBlock.Marker.Number -> "$value. "
        is MarkdownBlock.Marker.Task -> if (isDone) "$BULLET[x] " else "$BULLET[ ] "
        MarkdownBlock.Marker.None -> ""
    }

/** この印の項目に入れ子にした箇条書きの字下げ */
internal fun MarkdownBlock.Marker.indent(): String =
    when (this) {
        is MarkdownBlock.Marker.Task -> " ".repeat(BULLET.length)
        else -> " ".repeat(toText().length)
    }

/**
 * [row] 行目の [column] 列目のセルの前に置く区切り。[first] は、表の前に置く区切りである。
 *
 * 表計算のアプリに貼れるように、列をタブで、行を改行で区切る。文の無いセルは選べないため、続くセルの前でその分のタブも足す。
 */
internal fun MarkdownBlock.Table.separatorBefore(
    row: Int,
    column: Int,
    first: String,
): String {
    val blanks = rows[row].take(column).takeLastWhile { cell -> cell.content.all { it is MarkdownBlock.Images } }.size
    val start = if (row == 0) first else "\n"
    return if (blanks == column) start + "\t".repeat(column) else "\t".repeat(blanks + 1)
}

private const val BULLET = "- "
