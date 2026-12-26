package dev.clomie.octavo.core.yaml

import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Compose
import it.krzeminski.snakeyaml.engine.kmp.exceptions.YamlEngineException
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.SequenceNode

/** [text] を読む。YAML として読めなければ null を返す */
internal fun readYaml(text: String): Node? =
    try {
        Compose(LoadSettings()).compose(text)
    } catch (_: YamlEngineException) {
        null
    }

/** YAML の `1.10` や `on` を、数や真偽の値に直さず、書いてあるとおりに読む */
internal val Node.text: String? get() = (this as? ScalarNode)?.value

/** 1 つの値か、値の並び。GitHub Actions は、どちらの書き方も同じ意味に読む */
internal val Node?.texts: List<String>
    get() =
        when (this) {
            is ScalarNode -> listOf(value)
            is SequenceNode -> value.mapNotNull { it.text }
            else -> emptyList()
        }

internal val Node?.entries: List<Pair<String, Node>>
    get() =
        (this as? MappingNode)?.value.orEmpty().mapNotNull { (key, value) -> key.text?.let { it to value } }

internal operator fun Node?.get(key: String): Node? = entries.firstOrNull { it.first == key }?.second
