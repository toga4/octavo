package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import kotlinx.serialization.Serializable

/** 端末に残す、書きかけの行 */
@Serializable
data class EditDraft(
    val place: CodePlace,
    val lines: LineRange,
    /** 直す前の行 */
    val before: String,
    val text: String = before,
    /** コミットの文。書いていなければ空 */
    val message: String = "",
) {
    val isWritten: Boolean get() = text != before || message.isNotBlank()

    /** 同じ所を、同じ内容から直している */
    fun isSameAs(other: EditDraft) = place == other.place && lines == other.lines && before == other.before
}

@Serializable
data class EditDrafts(
    private val drafts: List<EditDraft> = emptyList(),
) {
    /** [opened] の続きがあれば返す */
    fun continuing(opened: EditDraft): EditDraft = drafts.find { it.isSameAs(opened) } ?: opened

    /** [draft] を残す。書いていなければ消す */
    fun with(draft: EditDraft): EditDrafts =
        EditDrafts(drafts.filterNot { it.isSameAs(draft) } + listOfNotNull(draft.takeIf { it.isWritten }))
}
