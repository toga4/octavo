package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.text.takeWhole

/**
 * どのジョブでも GitHub Actions が足す、中身の無い失敗の説明か。
 *
 * ログの `##[error]` の行と、同じ文の annotation の両方で、原因として選ばない。
 */
internal fun isGenericFailure(text: String) = ActionsBoilerplate.matches(text.trim())

internal fun isFailureLine(line: String) = line.isNotBlank() && Failure.containsMatchIn(line) && !isNoise(line)

/** 失敗の書き方に見えても、原因ではない行か */
internal fun isNoise(line: String) = NoisePattern.containsMatchIn(line)

/** 時刻の列と色の記号を取り除き、タブを空白にする */
internal fun cleanLogLine(raw: String): String = withoutColors(colorfulLogLine(raw))

/** 時刻の列を取り除き、タブを空白にする。色の記号は残す */
internal fun colorfulLogLine(raw: String): String =
    // 1 行が数十万文字になるログがある。この後の正規表現と描画が遅くならないように、先に切る
    raw
        .takeWhole(MAX_RAW_LENGTH)
        .replace(Timestamp, "")
        .replace('\t', ' ')
        .trimEnd()

/** 色の記号を取り除く */
internal fun withoutColors(line: String): String = if (ESCAPE in line) line.replace(Ansi, "").trimEnd() else line

private const val MAX_RAW_LENGTH = 4000
private const val ESCAPE = '\u001B'

private val Timestamp = Regex("""^\uFEFF?\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(\.\d+)?Z """)
private val Ansi = Regex("""\u001B\[[0-9;?]*[ -/]*[@-~]""")

/** どのジョブでも GitHub Actions が足す、中身の無い失敗の説明 */
private val ActionsBoilerplate =
    Regex(
        """Process completed with exit code \d+\.?|The process '.*' failed with exit code \d+|The operation was canceled\.?""",
    )

/** 失敗を示す書き方。大文字と小文字は、書き方ごとに決まっているため区別する */
private val Failure =
    Regex(
        listOf(
            """\b(fatal )?[Ee]rror(\[\w+])?:""",
            """\b[Ee]rror (TS|CS|C|E|LNK)\d+""",
            """^\s*e: """,
            """(^|\s)(--- )?FAIL(ED|URE)?\b""",
            """^\s*panic\b""",
            """\bpanicked at\b""",
            """Traceback \(most recent call last\)""",
            """^\s*\S*(Error|Exception)(:|$| at )""",
            """^E {3}""",
            """^\s*●""",
            """\b[1-9]\d* (failed|failures?|errors?)\b""",
            """\b(Timeout|timed out|Out of memory)\b""",
        ).joinToString("|"),
    )

/** 失敗の書き方に見えても、原因ではない行 */
private val NoisePattern =
    Regex(
        listOf(
            """^\s*(\[command]|level=|time=|##\[)""",
            """\b0 (failed|failures?|errors?)\b""",
            """^\s*> Task :.*(SKIPPED|UP-TO-DATE|NO-SOURCE|FROM-CACHE)""",
            """Errors? ?(SKIPPED|UP-TO-DATE)""",
        ).joinToString("|"),
    )
