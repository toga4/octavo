package dev.clomie.octavo.core.notes

/** 1 回のコピーで コピーするもの */
data class Handoff(
    val notes: List<Note>,
    val failures: List<FailedCheck>,
) {
    val count: Int get() = notes.size + failures.size

    val noteIds: Set<Int> get() = notes.mapTo(mutableSetOf()) { it.id }

    fun countOf(part: Part): Int =
        when (part) {
            Part.Notes -> notes.size
            Part.Failures -> failures.size
        }

    fun without(part: Part): Handoff =
        when (part) {
            Part.Notes -> copy(notes = emptyList())
            Part.Failures -> copy(failures = emptyList())
        }

    /** コピーする文。どの画面からコピーしても、コメント、CI の失敗の順に並べる */
    fun toMessage(): String =
        listOf(notes.toMessage(), failures.toMessage()).filter { it.isNotEmpty() }.joinToString("\n\n")

    enum class Part { Notes, Failures }
}
