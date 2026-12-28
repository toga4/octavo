package dev.clomie.octavo.feature.packages

import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.github.RepositoryRef

internal fun samplePackage(
    name: String,
    count: Int?,
    visibility: PackageVisibility = PackageVisibility.Public,
    type: PackageType = PackageType.Npm,
) = PackageItem(
    name.hashCode().toLong(),
    PackageRef("toga4", isOrganization = false, type, name),
    visibility,
    RepositoryRef("toga4", "octavo"),
    count,
    "https://github.com/toga4",
)
