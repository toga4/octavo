package dev.clomie.octavo.core.query

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.task.SharedRead
import kotlinx.coroutines.CoroutineScope

/**
 * 検索の条件の値の候補を GitHub から読み、読んだものをすべて [onFound] に渡す。
 *
 * 候補が出なくても検索はできるため、GitHub の失敗は見せない。
 */
class QueryFinder(
    private val api: QueryApi,
    private val scope: CoroutineScope,
    private val onFound: (Map<RemoteValues, List<Suggestion>>) -> Unit,
) {
    private var repository: RepositoryRef? = null
    private val finders = mutableMapOf<RemoteValues, ChoiceFinder<Suggestion>>()
    private var found = emptyMap<RemoteValues, List<Suggestion>>()

    /** 名前が [word] に合う [values] を探す。[repository] が変わったら、前に読んだものを捨てる */
    fun find(
        values: RemoteValues,
        repository: RepositoryRef?,
        word: String,
    ) {
        if (repository != this.repository) {
            this.repository = repository
            finders.clear()
            found = emptyMap()
        }
        finders.getOrPut(values) { finderOf(values, repository) }.find(word)
    }

    private fun finderOf(
        values: RemoteValues,
        repository: RepositoryRef?,
    ): ChoiceFinder<Suggestion> {
        val all = SharedRead(scope) { repository?.let { readAll(values, it) }.orEmpty() }
        return ChoiceFinder(
            scope,
            search = { word ->
                when (values) {
                    RemoteValues.People -> api.people(repository, word)
                    RemoteValues.Organizations -> api.organizations(word)
                    RemoteValues.Repositories -> api.repositories(word)
                    else -> all.get()
                }
            },
            onShow = { choices ->
                // 場所を変える前に始めた読み込みが、後から終わることがある
                if (repository == this.repository) {
                    found = found + (values to choices.items)
                    onFound(found)
                }
            },
        )
    }

    private suspend fun readAll(
        values: RemoteValues,
        repository: RepositoryRef,
    ): List<Suggestion> =
        when (values) {
            RemoteValues.Labels -> api.labels(repository)
            RemoteValues.Milestones -> api.milestones(repository)
            RemoteValues.Languages -> api.languages(repository)
            RemoteValues.Categories -> api.categories(repository)
            else -> emptyList()
        }
}
