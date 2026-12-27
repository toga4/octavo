package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.code.placeText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class AnnotationNode(
    val path: String,
    @SerialName("start_line") val startLine: Int? = null,
    @SerialName("annotation_level") val level: String? = null,
    val title: String? = null,
    val message: String? = null,
) {
    /** 失敗の注釈で、`Process completed with exit code 1.` のような、どのジョブにも付く文ではないもの */
    val isFailure: Boolean get() = level == "failure" && !message.isNullOrBlank() && !isGenericFailure(message)

    /** GitHub Actions は、ファイルを指せない注釈を、パス `.github` の行に付ける */
    val isLocated: Boolean get() = path != ".github" && startLine != null

    /** 注釈が 1 つだけのとき、文のすべての行 */
    fun lines(): List<String> {
        val text = message.orEmpty()
        val heading = listOfNotNull(title).filter { it !in text }
        return (heading + text.lines()).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 注釈が複数あるとき、1 つにつき 1 行で見せる */
    fun summary(): String {
        val lines = message.orEmpty().lines().map { it.trim() }
        val first = lines.firstOrNull { it.isNotEmpty() }.orEmpty()
        return if (isLocated) "${placeText(path, "$startLine")} $first" else first
    }
}
