package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.diff.Syntax

/** 名前を書いてある 1 行 */
class Usage(
    /** リポジトリの中の、ファイルのパス */
    val path: String,
    val number: Int,
    val line: SourceLine,
    /** 名前を定義している */
    val isDefinition: Boolean,
)

/** 押した名前と、その定義と参照元 */
data class Usages(
    val name: String,
    /** 押した行 */
    val number: Int,
    val found: List<Usage> = emptyList(),
    /** ほかのファイルを探している */
    val isSearching: Boolean = false,
    /** 多すぎて、探していないファイルがある */
    val isPartial: Boolean = false,
    val error: String? = null,
) {
    val definitions: List<Usage> get() = found.filter { it.isDefinition }
    val references: List<Usage> get() = found.filterNot { it.isDefinition }
}

/** [path] のファイルの [lines] から、[name] を書いてある行を探す。コメントと文字列の中は含まない */
internal fun findUsages(
    path: String,
    lines: List<SourceLine>,
    name: String,
): List<Usage> {
    val syntax = Syntax.of(path)
    return lines.mapIndexedNotNull { index, line ->
        val found = line.occurrences(name).ifEmpty { return@mapIndexedNotNull null }
        Usage(path, index + 1, line, found.any { syntax?.isDefinition(line.text, it) == true })
    }
}
