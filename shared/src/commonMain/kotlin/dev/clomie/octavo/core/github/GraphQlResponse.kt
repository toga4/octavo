package dev.clomie.octavo.core.github

/**
 * GraphQL の応答。
 *
 * 一部の項目だけが読めないとき、GitHub は読めた項目と [errors] の両方を返す。
 */
class GraphQlResponse<T>(
    private val data: T,
    private val errors: List<String>,
) {
    /** 1 つでも読めない項目があれば、失敗にする */
    fun complete(): T = if (errors.isEmpty()) data else throw GitHubException.Refused(errors.first())

    /** 読めた項目だけを使う。読めない項目が何を表すかは、呼び出し側が決める */
    fun readable(): T = data
}
