package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.yaml.entries
import dev.clomie.octavo.core.yaml.get
import dev.clomie.octavo.core.yaml.readYaml
import dev.clomie.octavo.core.yaml.text
import dev.clomie.octavo.core.yaml.texts
import it.krzeminski.snakeyaml.engine.kmp.nodes.Node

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
    val root = readYaml(text)
    val trigger = root["on"] ?: return null
    val event = "workflow_dispatch"
    if (event !in trigger.texts && trigger.entries.none { it.first == event }) return null
    return ManualWorkflow(
        file,
        // 名前を付けていなければ、GitHub はファイルのパスで呼ぶ
        root["name"]?.text ?: ".github/workflows/$file",
        trigger[event]["inputs"].entries.map { (name, definition) -> readInput(name, definition) },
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
                WorkflowInput.Kind.Options(definition["options"].texts)
            }

            else -> {
                WorkflowInput.Kind.Text
            }
        },
)
