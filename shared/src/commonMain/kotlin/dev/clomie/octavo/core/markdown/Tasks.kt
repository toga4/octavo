package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.markdown.MarkdownBlock.Item
import dev.clomie.octavo.core.markdown.MarkdownBlock.Marker

/** 本文のチェックボックスの項目。[text] は、同じ項目かどうかを見分けるための、項目の文 */
data class MarkdownTask(
    val isDone: Boolean,
    val text: String,
)

/** 本文のチェックボックスを、上から順に返す */
fun List<MarkdownBlock>.tasks(): List<MarkdownTask> {
    val tasks = mutableListOf<MarkdownTask>()
    val _ =
        mapItems { item ->
            item.also { (marker, content) ->
                if (marker is Marker.Task) tasks += MarkdownTask(marker.isDone, content.firstOrNull().plainText())
            }
        }
    return tasks
}

private fun MarkdownBlock?.plainText(): String =
    when (this) {
        is MarkdownBlock.Paragraph -> text.joinToString("") { it.text }
        is MarkdownBlock.Details -> summary.joinToString("") { it.text }
        else -> ""
    }

/** 上から [index] 番目のチェックボックスを切り替える */
fun List<MarkdownBlock>.toggleTask(index: Int): List<MarkdownBlock> =
    mapItems { item ->
        val task = item.marker as? Marker.Task
        if (task?.index == index) item.copy(marker = task.copy(isDone = !task.isDone)) else item
    }

/** [before] の [index] 番目を切り替えた項目を、元に戻す。その後に読み直して別の内容になっていれば、変えない */
fun List<MarkdownBlock>.untoggleTask(
    index: Int,
    before: List<MarkdownBlock>,
): List<MarkdownBlock> {
    val task = before.tasks()[index]
    return if (tasks().getOrNull(index) == task.copy(isDone = !task.isDone)) toggleTask(index) else this
}

internal fun List<MarkdownBlock>.numberTasks(): List<MarkdownBlock> {
    var count = 0
    return mapItems { item ->
        val task = item.marker as? Marker.Task ?: return@mapItems item
        item.copy(marker = task.copy(index = count++))
    }
}

/** すべての一覧の項目を、入れ子の中も含めて、上から順に [transform] で変える */
private fun List<MarkdownBlock>.mapItems(transform: (Item) -> Item): List<MarkdownBlock> {
    fun List<Item>.mapEach() = map { item -> transform(item).let { it.copy(content = it.content.mapItems(transform)) } }

    return map { block ->
        when (block) {
            is MarkdownBlock.Items -> {
                block.copy(items = block.items.mapEach())
            }

            is MarkdownBlock.Footnotes -> {
                block.copy(notes = block.notes.mapEach())
            }

            is MarkdownBlock.Quote -> {
                block.copy(content = block.content.mapItems(transform))
            }

            is MarkdownBlock.Alert -> {
                block.copy(content = block.content.mapItems(transform))
            }

            is MarkdownBlock.Details -> {
                block.copy(content = block.content.mapItems(transform))
            }

            is MarkdownBlock.Table -> {
                block.copy(
                    rows = block.rows.map { row -> row.map { it.copy(content = it.content.mapItems(transform)) } },
                )
            }

            is MarkdownBlock.Heading,
            is MarkdownBlock.Paragraph,
            is MarkdownBlock.Images,
            is MarkdownBlock.Code,
            is MarkdownBlock.Diagram,
            MarkdownBlock.Divider,
            -> {
                block
            }
        }
    }
}
