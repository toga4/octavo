package dev.clomie.octavo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** パッケージの依存の向きと、画面に付けるテストを確かめる。決まりは CLAUDE.md の「構成」と「画面の書き方」にある */
class ArchitectureTest {
    @Test
    fun followsDependencyRules() {
        val sources =
            File("src")
                .walk()
                .filter { "Main" in it.path && it.extension == "kt" }
                .toList()

        assertTrue(sources.isNotEmpty())
        assertEquals(emptyList(), sources.flatMap { violations(it.path, it.readText()) })
    }

    @Test
    fun findsViolations() {
        val source =
            """
            import dev.clomie.octavo.core.github.Session
            import dev.clomie.octavo.feature.login.LoginViewModel
            """.trimIndent()

        assertEquals(emptyList(), violations("$SOURCES/feature/login/LoginScreen.kt", source))
        assertEquals(1, violations("$SOURCES/feature/pull/PullScreen.kt", source).size)
        assertEquals(1, violations("$SOURCES/core/design/Avatar.kt", source).size)
        assertEquals(emptyList(), violations("$SOURCES/App.kt", source))
    }

    @Test
    fun testsEveryScreen() {
        val names =
            File("src")
                .walk()
                .filter { it.extension == "kt" }
                .map { it.nameWithoutExtension }
                .toSet()

        assertEquals(emptyList(), missingTests(names))
        assertEquals(listOf("ListViewModelTest", "ListScreens"), missingTests(setOf("ListViewModel", "ListScreen")))
    }

    /** ViewModel のテストと、画面の描画のうち、無いもの */
    private fun missingTests(names: Set<String>): List<String> =
        names
            .mapNotNull {
                when {
                    it.endsWith("ViewModel") -> "${it}Test"
                    it.endsWith("Screen") -> "${it}s"
                    else -> null
                }
            }.filter { it !in names }

    /** 機能のパッケージは自分の機能だけを参照し、共通の部品は機能を参照しない */
    private fun violations(
        path: String,
        source: String,
    ): List<String> {
        val area = path.substringAfter("dev/clomie/octavo/").split('/')
        if (area.first() !in setOf("feature", "core")) return emptyList()
        val own = area[1].takeIf { area.first() == "feature" }
        return FeaturePackage
            .findAll(source)
            .map { it.groupValues[1] }
            .filter { it != own }
            .distinct()
            .map { "$path -> $it" }
            .toList()
    }

    private companion object {
        const val SOURCES = "src/commonMain/kotlin/dev/clomie/octavo"
        val FeaturePackage = Regex("""dev\.clomie\.octavo\.feature\.(\w+)""")
    }
}
