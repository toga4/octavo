package dev.clomie.octavo.core.notes

/** Claude に渡す、失敗した CI のチェック 1 つ */
data class FailedCheck(
    val name: String,
    val workflow: String?,
    /** 原因の行。読めなかったときは空 */
    val excerpt: List<String>,
    /** 原因のファイル。annotation が指したファイルは、PR が変更していなくても渡す */
    val path: String?,
    val line: Int?,
    /** ログを開く URL */
    val url: String?,
)

/**
 * 失敗したチェックを、Claude の入力欄に貼る文にまとめる。
 *
 * 書き方は [Note] の [toMessage] と同じで、英語の見出し行にコードの囲みを続ける。
 */
fun List<FailedCheck>.toMessage(): String = joinToString("\n\n") { it.toMessage() }

private fun FailedCheck.toMessage(): String {
    val workflowName = workflow?.let { " in workflow `$it`" }.orEmpty()
    val place =
        when {
            path == null -> ""
            line == null -> " at `$path`"
            else -> " at `$path` line $line"
        }
    return listOfNotNull(
        "CI check `$name` failed$workflowName$place:",
        excerpt.takeIf { it.isNotEmpty() }?.let { fenced("text", it) },
        url?.let { "Log: $it" },
    ).joinToString("\n")
}
