package dev.clomie.octavo.core.notes

/** [lines] を、言語名 [language] つきのコードの囲みにする。囲みは、コードの中のバッククォートの並びより長くする */
internal fun fenced(
    language: String,
    lines: List<String>,
): String {
    val longest = Backquotes.findAll(lines.joinToString("\n")).maxOfOrNull { it.value.length } ?: 0
    val fence = "`".repeat(maxOf(MIN_FENCE, 1 + longest))
    return (listOf(fence + language) + lines + fence).joinToString("\n")
}

private val Backquotes = Regex("`+")
private const val MIN_FENCE = 3
