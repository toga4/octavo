package dev.clomie.octavo.core.label

import dev.clomie.octavo.core.github.Nodes
import kotlinx.serialization.Serializable

/** PR か Issue に付いたラベル。[color] は、読めない形だったときに null になる */
data class Label(
    val name: String,
    val color: LabelColor?,
)

/** GraphQL のラベル。問い合わせには [FIELDS] を使う */
@Serializable
class LabelNode(
    private val name: String,
    private val color: String,
) {
    companion object {
        const val FIELDS = "labels(first: 100) { ${Nodes.PAGE_INFO} nodes { name color } }"

        /** 1 ページに収まらないほど多いラベルは、並べても読めないため捨てる */
        fun toLabels(labels: Nodes<LabelNode>?): List<Label> =
            labels?.firstPage().orEmpty().map { Label(it.name, LabelColor.parse(it.color)) }
    }
}
