package dev.clomie.octavo.feature.packages

import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class PackagesScreens {
    @Test
    fun list() =
        renderScreen("packages") {
            PackagesScreen(
                PackagesUiState(
                    listOf(PackageType.Container, PackageType.Npm),
                    PackageType.Npm,
                    PagedList(
                        listOf(
                            samplePackage("octavo-wrap", 12),
                            samplePackage("octavo-colors", 3, PackageVisibility.Private),
                        ),
                        null,
                    ),
                ),
                onChangeType = {},
                onRefresh = {},
                onReadMore = {},
                onOpen = {},
            )
        }

    @Test
    fun empty() =
        renderScreen("packages-empty") {
            PackagesScreen(PackagesUiState(list = PagedList(emptyList(), null)), {}, {}, {}, {})
        }
}
