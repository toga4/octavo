package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** GitHub Packages の種類。GitHub の一覧は、種類ごとにしか読めない */
enum class PackageType(
    val label: String,
    /** API と URL の中の名前 */
    val path: String,
) {
    Container("Container", "container"),
    Npm("npm", "npm"),
    Maven("Maven", "maven"),
    NuGet("NuGet", "nuget"),
    RubyGems("RubyGems", "rubygems"),

    /** container の前に使っていた、古い置き場所 */
    Docker("Docker", "docker"),
}

/** 利用者か organization が持つ、1 つの Package */
@Serializable
data class PackageRef(
    val owner: String,
    /** リポジトリの中の URL からは分からず、null にする */
    val isOrganization: Boolean?,
    val type: PackageType,
    /** container では、`/` を含むことがある */
    val name: String,
)
