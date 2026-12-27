package dev.clomie.octavo.core.label

import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.pick.Choice
import kotlinx.serialization.Serializable

/** リポジトリのラベル。[color] は、読めない形だったときに null になる */
@Serializable
data class Label(
    val id: String,
    val name: String,
    val color: LabelColor?,
    val description: String? = null,
) : Choice {
    override val key get() = id

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}

/** [label] を付けるか、外した一覧 */
fun List<Label>.set(
    label: Label,
    isOn: Boolean,
): List<Label> = filterNot { it.id == label.id } + listOfNotNull(label.takeIf { isOn })

/** GraphQL のラベル。PR か Issue に付いたラベルの問い合わせには [FIELDS] を使う */
@Serializable
class LabelNode(
    private val id: String,
    private val name: String,
    private val color: String,
    private val description: String? = null,
) {
    fun toLabel() = Label(id, name, LabelColor.parse(color), description?.ifBlank { null })

    companion object {
        const val NODE_FIELDS = "id name color description"
        const val FIELDS = "labels(first: 100) { ${Nodes.PAGE_INFO} nodes { $NODE_FIELDS } }"

        /** 1 ページに収まらないほど多いラベルは、並べても読めないため捨てる */
        fun toLabels(labels: Nodes<LabelNode>?): List<Label> = labels?.firstPage().orEmpty().map { it.toLabel() }
    }
}
