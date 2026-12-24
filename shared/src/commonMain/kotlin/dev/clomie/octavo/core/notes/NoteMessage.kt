package dev.clomie.octavo.core.notes

import dev.clomie.octavo.core.diff.DiffSide

/**
 * コメントを、Claude の入力欄に貼る文にまとめる。
 *
 * 書き方は、Claude のデスクトップアプリが差分へのコメントを入力欄に入れるときの形に合わせる。
 */
fun List<Note>.toMessage(): String = joinToString("\n\n") { it.toMessage() }

private fun Note.toMessage(): String {
    val lines = if (start == end) "line $start" else "lines $start-$end"
    val version = if (side == DiffSide.Before) " (before changes)" else ""
    val shown =
        if (code.size > MAX_LINES) code.take(MAX_LINES) + "… (${code.size - MAX_LINES} more lines)" else code
    // コードの中のバッククォートの並びより長くする
    val fence =
        "`".repeat(maxOf(3, 1 + (Backquotes.findAll(code.joinToString("\n")).maxOfOrNull { it.value.length } ?: 0)))
    return listOf(
        "In `$path` at $lines$version:",
        fence + path.substringAfterLast('/').substringAfterLast('.', ""),
        shown.joinToString("\n"),
        fence,
        text.trim(),
    ).joinToString("\n")
}

private val Backquotes = Regex("`+")
private const val MAX_LINES = 40
