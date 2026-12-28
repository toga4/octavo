package dev.clomie.octavo.feature.packages

import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType

/**
 * [version] を入れるコマンド。GitHub の Web が Package の画面に見せるものと同じ形にする。
 *
 * Maven の名前は、groupId と artifactId を `.` でつないだもので、分ける所を決められないため、null にする。
 * 前の Docker の置き場所は、GitHub が container に替えたため、null にする。
 */
internal fun PackageRef.installCommand(version: PackageVersion): String? =
    when (type) {
        PackageType.Container -> "docker pull ghcr.io/${owner.lowercase()}/$name${version.reference}"
        PackageType.Npm -> "npm install @${owner.lowercase()}/$name@${version.name}"
        PackageType.NuGet -> "dotnet add package $name --version ${version.name}"
        PackageType.RubyGems -> "gem install $name --version \"${version.name}\""
        PackageType.Maven, PackageType.Docker -> null
    }

/** container の版の指し方。タグが無ければ、digest で指す */
private val PackageVersion.reference get() = tags.firstOrNull()?.let { ":$it" } ?: "@$name"
