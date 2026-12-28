package dev.clomie.octavo.feature.packages

import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class PackageScreens {
    @Test
    fun container() = render("package-container", container)

    @Test
    fun untagged() = render("package-untagged", container.copy(showsUntagged = true))

    @Test
    fun light() = render("package-light", container, isDark = false)

    @Test
    fun maven() {
        val item = samplePackage("dev.example.wrap", 2, type = PackageType.Maven)
        val versions = listOf(version(1, "1.1.0", 3), version(2, "1.0.0", 40))
        render("package-maven", PackageUiState(item.ref, item, PagedList(versions, null)))
    }

    private fun render(
        name: String,
        state: PackageUiState,
        isDark: Boolean = true,
    ) = renderScreen(name, darkTheme = isDark) {
        PackageScreen(state, {}, {}, {}, {}, {}, {}, {}, now = now)
    }

    private fun version(
        id: Long,
        name: String,
        age: Int,
        vararg tags: String,
    ) = PackageVersion(id, name, tags.toList(), now - age.days - 2.hours)

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val container =
        samplePackage("octavo/ci", null, type = PackageType.Container).let { item ->
            val versions =
                listOf(
                    version(1, "sha256:7d1a0c94e2b35f68", 0, "v0.1.505", "latest"),
                    version(2, "sha256:e09b61f3a7c2d845", 0),
                    version(3, "sha256:41c8d57e90ab36f2", 0),
                    version(4, "sha256:b2f6e4830d9c71a5", 9, "v0.1.480"),
                )
            PackageUiState(item.ref, item, PagedList(versions, null))
        }
}
