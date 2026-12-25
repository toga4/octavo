package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.core.pick.Choice
import it.krzeminski.snakeyaml.engine.kmp.api.LoadSettings
import it.krzeminski.snakeyaml.engine.kmp.api.lowlevel.Compose
import it.krzeminski.snakeyaml.engine.kmp.exceptions.YamlEngineException
import it.krzeminski.snakeyaml.engine.kmp.nodes.MappingNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node
import it.krzeminski.snakeyaml.engine.kmp.nodes.ScalarNode
import it.krzeminski.snakeyaml.engine.kmp.nodes.SequenceNode

/** 手動で実行できるワークフロー */
data class ManualWorkflow(
    /** `release.yaml` のような、ファイルの名前 */
    val file: String,
    val name: String,
    val inputs: List<WorkflowInput>,
) : Choice {
    override val key get() = file

    override fun matches(word: String) =
        name.contains(word, ignoreCase = true) || file.contains(word, ignoreCase = true)
}

/** 手動で実行するときの入力欄 */
data class WorkflowInput(
    val name: String,
    val description: String?,
    val isRequired: Boolean,
    /** 入力しなかったときに GitHub が使う値。決めていなければ空 */
    val default: String,
    val kind: Kind,
) {
    sealed interface Kind {
        data object Text : Kind

        data object Number : Kind

        /** `true` か `false` */
        data object Toggle : Kind

        data class Options(
            val values: List<String>,
        ) : Kind

        /** リポジトリの environment から選ぶ */
        data object Environment : Kind
    }

    /** 初めに欄に入れておく値 */
    val initial: String
        get() =
            when (kind) {
                is Kind.Toggle -> default.toBoolean().toString()

                // GitHub の Web と同じく、既定が無ければ最初の選択肢を選ぶ
                is Kind.Options -> default.ifEmpty { kind.values.firstOrNull().orEmpty() }

                is Kind.Text, is Kind.Number, is Kind.Environment -> default
            }
}

/** ワークフローのファイルの [text] を読む。手動で実行できないか、YAML として読めなければ null を返す */
internal fun readManualWorkflow(
    file: String,
    text: String,
): ManualWorkflow? {
    val root =
        try {
            Compose(LoadSettings()).compose(text)
        } catch (_: YamlEngineException) {
            return null
        }
    val trigger = root["on"] ?: return null
    val event = "workflow_dispatch"
    val inputs =
        when (trigger) {
            is ScalarNode -> if (trigger.value == event) emptyList() else return null
            is SequenceNode -> if (trigger.value.any { it.text == event }) emptyList() else return null
            is MappingNode -> if (event in trigger.keys) trigger[event]["inputs"].entries else return null
            else -> return null
        }
    return ManualWorkflow(
        file,
        // 名前を付けていなければ、GitHub はファイルのパスで呼ぶ
        root["name"]?.text ?: ".github/workflows/$file",
        inputs.map { (name, definition) -> readInput(name, definition) },
    )
}

private fun readInput(
    name: String,
    definition: Node,
) = WorkflowInput(
    name = name,
    description = definition["description"]?.text?.trim()?.ifEmpty { null },
    isRequired = definition["required"]?.text.toBoolean(),
    default = definition["default"]?.text.orEmpty(),
    kind =
        when (definition["type"]?.text) {
            "number" -> {
                WorkflowInput.Kind.Number
            }

            "boolean" -> {
                WorkflowInput.Kind.Toggle
            }

            "environment" -> {
                WorkflowInput.Kind.Environment
            }

            "choice" -> {
                WorkflowInput.Kind
                    .Options((definition["options"] as? SequenceNode)?.value.orEmpty().mapNotNull { it.text })
            }

            else -> {
                WorkflowInput.Kind.Text
            }
        },
)

/** YAML の `1.10` や `on` を、数や真偽の値に直さず、書いてあるとおりに読む */
private val Node.text: String? get() = (this as? ScalarNode)?.value

private val Node?.entries: List<Pair<String, Node>>
    get() =
        (this as? MappingNode)?.value.orEmpty().mapNotNull { (key, value) -> key.text?.let { it to value } }

private val Node.keys: List<String> get() = entries.map { it.first }

private operator fun Node?.get(key: String): Node? = entries.firstOrNull { it.first == key }?.second
