package dev.clomie.octavo.core.github

/**
 * GraphQL の応答。
 *
 * 一部の項目だけが読めないとき、GitHub は読めた項目と、読めない理由の両方を返す。
 */
class GraphQlResponse<T>(
    /** 読めた項目。読めない項目が何を表すかは、呼び出し側が決める */
    val readable: T,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String?,
) {
    /** 1 つでも読めない項目があれば、失敗にする */
    fun complete(): T = if (error == null) readable else throw GitHubException.Refused(error)
}
