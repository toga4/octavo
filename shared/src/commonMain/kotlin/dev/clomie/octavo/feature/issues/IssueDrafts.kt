package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.storage.JsonFile
import kotlinx.serialization.Serializable

/** 書きかけの Issue を 1 つ残す場所 */
interface DraftSlot {
    val draft: IssueDraft

    /** Issue を作るリポジトリを、選び直せる */
    val canChangeRepository: Boolean

    suspend fun save(draft: IssueDraft)
}

/** 最初の画面で書く Issue。リポジトリは、書きながら選ぶ */
class HomeDraft(
    private val file: JsonFile<IssueDraft>,
) : DraftSlot {
    override val draft get() = file.state.value
    override val canChangeRepository get() = true

    override suspend fun save(draft: IssueDraft) = file.update { draft }
}

/** リポジトリの画面で書く Issue。ほかのリポジトリに書いた文が混ざらないように、リポジトリごとに残す */
class RepositoryDraft(
    private val repository: RepositoryRef,
    private val file: JsonFile<RepositoryDrafts>,
) : DraftSlot {
    override val draft get() = file.state.value.of(repository)
    override val canChangeRepository get() = false

    override suspend fun save(draft: IssueDraft) = file.update { it.put(draft) }
}

/** 端末に残す、リポジトリの画面で書きかけの Issue */
@Serializable
data class RepositoryDrafts(
    private val drafts: List<IssueDraft> = emptyList(),
) {
    fun of(repository: RepositoryRef): IssueDraft =
        drafts.find { it.repository == repository } ?: IssueDraft(repository)

    fun put(draft: IssueDraft) = RepositoryDrafts(drafts.filterNot { it.repository == draft.repository } + draft)
}
