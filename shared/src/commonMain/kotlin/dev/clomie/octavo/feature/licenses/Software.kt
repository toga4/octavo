package dev.clomie.octavo.feature.licenses

import kotlinx.serialization.Serializable

/** ほかの人が作り、アプリに入っているもの。一覧は、ビルドのときに依存から作る */
@Serializable
data class Software(
    val name: String,
    /** 同梱する書体では、版を記録していないため null */
    val version: String? = null,
    /** ライセンスの、短い名前 */
    val license: String,
    /** ライセンスの文のあるリソース */
    val texts: List<String>,
)

/**
 * ライセンスの [text] を、画面の幅で折り返して読めるように、段落に分ける。
 *
 * 元の文は、決まった文字数で改行し、段落を空行で区切っている。
 */
internal fun paragraphsOf(text: String): List<String> =
    text
        .lines()
        .map { it.trim() }
        // 見出しの上下に引いた線
        .filterNot { it.length > 2 && it.all { char -> char in "-=" } }
        .joinToString("\n")
        .split(BlankLines)
        .map { it.replace('\n', ' ').replace(Spaces, " ").trim() }
        .filter { it.isNotEmpty() }

private val BlankLines = Regex("\n{2,}")
private val Spaces = Regex(" {2,}")
