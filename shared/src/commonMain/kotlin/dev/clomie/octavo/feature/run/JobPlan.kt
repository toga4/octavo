package dev.clomie.octavo.feature.run

import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.yaml.entries
import dev.clomie.octavo.core.yaml.get
import dev.clomie.octavo.core.yaml.readYaml
import dev.clomie.octavo.core.yaml.text
import dev.clomie.octavo.core.yaml.texts

/**
 * ワークフローのファイルに書いた、ジョブとその依存。
 *
 * GitHub の API は依存を返さず、前のジョブを待っているジョブも返さない。
 */
class JobPlan internal constructor(
    /** 左の列から順に動く */
    private val columns: List<List<PlannedJob>>,
) {
    private val planned = columns.flatten()

    /** [run] のジョブを、書いたとおりの順に並べる。どのジョブか決められないものがあれば、間違った図を見せないように null を返す */
    internal fun toGraph(run: Run): JobGraph? {
        val found = run.jobs.groupBy { job -> find(job.name) ?: return null }
        return JobGraph(columns.map { column -> column.map { it.toBox(found[it].orEmpty(), run.state) } })
    }

    /** [name] に当てはまる書き方のうち、書いてある文字が最も多く合うもの */
    private fun find(name: String): PlannedJob? {
        val candidates = planned.filter { it.name.matches(name) }
        val longest = candidates.maxOfOrNull { it.name.length }
        return candidates.singleOrNull { it.name.length == longest }
    }
}

internal class PlannedJob(
    val id: String,
    val name: JobName,
    /** 終わるのを待つジョブ。ほかの前のジョブをたどれば分かるものは含まない */
    val needs: List<String>,
) {
    /** [jobs] は、このジョブから GitHub が作ったもの。行列と、別のワークフローの呼び出しでは、2 つ以上になる */
    fun toBox(
        jobs: List<Job>,
        run: RunState,
    ): JobBox {
        if (jobs.isEmpty()) {
            val state = if (run.isActive) RunState.Queued else RunState.Skipped
            return JobBox(id, title = null, listOf(JobRow(name.title ?: id, state, job = null)), needs)
        }
        val names = jobs.map { it.name }
        val title = if (jobs.size == 1) null else name.title ?: names.sharedWords() ?: id
        val labels = if (title == null) names else names.labelsUnder(title)
        return JobBox(id, title, jobs.zip(labels) { job, label -> JobRow(label, job.state, job) }, needs)
    }
}

/**
 * ジョブの名前の書き方。
 *
 * GitHub は、[text] の中の式を値に置き換える。
 * 続けて、行列のジョブには `(値, 値)` を、別のワークフローを呼び出すジョブには ` / 呼び出した先のジョブ` を付ける。
 */
internal class JobName(
    text: String,
    hasMatrix: Boolean,
    callsWorkflow: Boolean,
) {
    private val fixed = text.split(Expression)
    private val pattern =
        Regex(
            fixed.joinToString(".*") { Regex.escape(it) } +
                (if (hasMatrix) """(?: \(.*)?""" else "") +
                (if (callsWorkflow) "(?: / .*)?" else ""),
        )

    /** 式のほかに書いてある文字の数 */
    val length: Int = fixed.sumOf { it.length }

    /** 式を含まない名前。含めば null */
    val title: String? = fixed.singleOrNull()

    fun matches(name: String): Boolean = pattern.matches(name)

    private companion object {
        val Expression = Regex("""\$\{\{.*?\}\}""")
    }
}

/** ワークフローのファイルの [text] から、ジョブの計画を読む。ジョブが 1 つだけか、読めなければ null を返す */
internal fun readJobPlan(text: String): JobPlan? {
    val nodes = readYaml(text)["jobs"].entries.toMap()
    if (nodes.size < 2) return null
    val needs = nodes.mapValues { (_, node) -> node["needs"].texts.filter { it in nodes } }
    val columns = needs.inColumns() ?: return null
    val before = needs.everythingBefore(columns)
    return JobPlan(
        columns.map { column ->
            column.map { id ->
                val node = nodes[id]
                val name =
                    JobName(
                        node["name"]?.text ?: id,
                        hasMatrix = node["strategy"]["matrix"] != null,
                        callsWorkflow = node["uses"] != null,
                    )
                val direct = needs.getValue(id)
                PlannedJob(id, name, direct.filter { need -> direct.none { need in before.getValue(it) } })
            }
        },
    )
}

/** 前のジョブがすべて左の列にあるように分ける。依存が輪になっていれば null を返す */
private fun Map<String, List<String>>.inColumns(): List<List<String>>? {
    val placed = mutableSetOf<String>()
    return buildList {
        while (placed.size < this@inColumns.size) {
            val column = this@inColumns.filter { (id, needs) -> id !in placed && placed.containsAll(needs) }.keys
            if (column.isEmpty()) return null
            add(column.toList())
            placed += column
        }
    }
}

/** ジョブごとの、直接か間接に終わるのを待つすべてのジョブ */
private fun Map<String, List<String>>.everythingBefore(columns: List<List<String>>): Map<String, Set<String>> {
    val before = mutableMapOf<String, Set<String>>()
    columns.flatten().forEach { id ->
        val needs = getValue(id)
        before[id] = needs.toSet() + needs.flatMap { before.getValue(it) }
    }
    return before
}

/** すべての名前の初めにある、同じ言葉。無ければ null */
private fun List<String>.sharedWords(): String? =
    reduce { shared, name -> shared.commonPrefixWith(name) }
        .substringBeforeLast(' ', "")
        .trimEnd { it in SEPARATORS }
        .ifEmpty { null }

/** 名前から、箱の題名と、すべての名前に付く呼び出した先のジョブの名前を除いた、違いの分かる部分 */
private fun List<String>.labelsUnder(title: String): List<String> {
    val rests = map { it.removePrefix(title) }
    val called = rests.map { it.substringAfterLast(" / ", "") }.distinct().singleOrNull()
    return zip(rests) { name, rest ->
        val own = (if (called.isNullOrEmpty()) rest else rest.removeSuffix(" / $called")).trimStart { it in SEPARATORS }
        val isEnclosed = own.startsWith('(') && own.indexOf(')') == own.lastIndex
        (if (isEnclosed) own.substring(1, own.lastIndex) else own).ifEmpty { name }
    }
}

/** 題名と、その後に続く言葉の区切り */
private const val SEPARATORS = " :-/"
