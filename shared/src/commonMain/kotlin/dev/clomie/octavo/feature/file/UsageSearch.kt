package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 名前の定義と参照元を探し、進み具合を [onChange] へ渡す。別の名前を探し始めたら、前の名前を探すのをやめる */
internal class UsageSearch(
    private val scope: CoroutineScope,
    private val api: UsageApi,
    private val onChange: (Usages) -> Unit,
) {
    private var job: Job? = null

    /** 探し終えた名前。コード検索は 1 分に数回しか使えないため、同じ名前を探し直さない */
    private val finished = mutableMapOf<String, Usages>()

    /** [file] の [number] 行目で押した [name] を探す */
    fun start(
        file: OpenedFile,
        name: String,
        number: Int,
    ) {
        stop()
        val known = finished[name]
        if (known != null) {
            onChange(known.copy(number = number))
            return
        }
        // 同じファイルの中は、GitHub に問い合わせずに分かる
        var usages =
            Usages(name, number, findUsages(file.place.path, file.code?.lines.orEmpty(), name), isSearching = true)
        onChange(usages)
        job =
            scope.launch {
                usages =
                    try {
                        val isPartial =
                            api.search(file, name) { found ->
                                usages = usages.copy(found = usages.found + found)
                                onChange(usages)
                            }
                        usages.copy(isSearching = false, isPartial = isPartial).also { finished[name] = it }
                    } catch (e: GitHubException) {
                        usages.copy(isSearching = false, error = e.message)
                    }
                onChange(usages)
            }
    }

    fun stop() {
        job?.cancel()
    }
}
