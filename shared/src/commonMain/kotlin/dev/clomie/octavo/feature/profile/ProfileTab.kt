package dev.clomie.octavo.feature.profile

/** 利用者か organization のページの中のタブ */
enum class ProfileTab(
    internal val label: String,
    /** GitHub の Web で同じ内容を見せる場所 */
    private val path: String,
) {
    Overview("Overview", ""),
    Repositories("Repositories", "repositories"),

    Projects("Projects", "projects"),
    Packages("Packages", "packages"),

    /** 利用者だけにある */
    Stars("Stars", "stars"),
    ;

    internal fun urlOf(
        login: String,
        isOrganization: Boolean,
    ) = when {
        path.isEmpty() -> "https://github.com/$login"
        isOrganization -> "https://github.com/orgs/$login/$path"
        else -> "https://github.com/$login?tab=$path"
    }
}
