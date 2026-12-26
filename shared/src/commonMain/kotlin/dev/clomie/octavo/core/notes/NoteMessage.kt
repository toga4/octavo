package dev.clomie.octavo.core.notes

import dev.clomie.octavo.core.diff.DiffSide

/**
 * コメントを、コピーする文にまとめる。
 *
 * 書き方は、Claude のデスクトップアプリが差分へのコメントを入力欄に入れるときの形に合わせる。貼る先は決めないため、どこに貼っても読める形にする。
 */
fun List<Note>.toMessage(): String = joinToString("\n\n") { it.toMessage() }

private fun Note.toMessage(): String {
    val lines = if (start == end) "line $start" else "lines $start-$end"
    val version = if (side == DiffSide.Before) " (before changes)" else ""
    val shown =
        if (code.size > MAX_LINES) code.take(MAX_LINES) + "… (${code.size - MAX_LINES} more lines)" else code
    return listOf(
        "In `$path` at $lines$version:",
        fenced(path.substringAfterLast('/').substringAfterLast('.', ""), shown),
        text.trim(),
    ).joinToString("\n")
}

private const val MAX_LINES = 40
