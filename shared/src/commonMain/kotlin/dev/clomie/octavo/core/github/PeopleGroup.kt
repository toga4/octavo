package dev.clomie.octavo.core.github

/** 利用者か organization につながる人の集まり */
enum class PeopleGroup(
    val label: String,
    /** URL の中の名前 */
    internal val path: String,
) {
    Followers("フォロワー", "followers"),
    Following("フォロー中", "following"),

    /** organization のメンバー。所属していなければ、公開しているメンバーだけを読める */
    Members("メンバー", "people"),
    ;

    /** GitHub の Web での、[login] の一覧 */
    fun urlOf(login: String): String =
        if (this == Members) "https://github.com/orgs/$login/$path" else "https://github.com/$login?tab=$path"
}
