package dev.clomie.octavo.core.label

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class LabelApi(
    private val gitHub: GitHubClient,
) {
    /** [repository] で使えるラベルを、名前の順にすべて読む */
    suspend fun all(repository: RepositoryRef): List<Label> {
        suspend fun page(after: String?) =
            gitHub
                .graphql<LabelsData>(LABELS_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("after", after)
                }.complete()
                .repository.labels ?: Nodes.none()
        return page(after = null).all(::page).map { it.toLabel() }
    }

    /** PR か Issue [itemId] に、[label] を付けるか、外す */
    suspend fun set(
        itemId: String,
        label: Label,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "addLabelsToLabelable" else "removeLabelsFromLabelable") {
        put("labelableId", itemId)
        putJsonArray("labelIds") { add(label.id) }
    }

    private companion object {
        const val LABELS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                labels(first: 100, after: ${'$'}after, orderBy: {field: NAME, direction: ASC}) {
                  ${Nodes.PAGE_INFO} nodes { ${LabelNode.NODE_FIELDS} }
                }
              }
            }
        """
    }
}

@Serializable
private class LabelsData(
    val repository: LabelsRepository,
)

@Serializable
private class LabelsRepository(
    val labels: Nodes<LabelNode>? = null,
)
