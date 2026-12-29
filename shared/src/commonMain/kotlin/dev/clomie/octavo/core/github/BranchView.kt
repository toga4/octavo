package dev.clomie.octavo.core.github

/** ブランチの一覧に並べるもの。GitHub の Web と同じ分け方にする */
enum class BranchView(
    val label: String,
    /** URL の中の名前 */
    internal val path: String,
) {
    All("All branches", "all"),

    /** 利用者が最後のコミットを書いたもの */
    Yours("Yours", "yours"),

    /** この 3 か月にコミットがあるもの */
    Active("Active", "active"),
    Stale("Stale", "stale"),
    ;

    /** GitHub の Web での、[repository] の一覧 */
    fun urlIn(repository: RepositoryRef): String = "https://github.com/$repository/branches/$path"
}
