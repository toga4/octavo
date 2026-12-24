package dev.clomie.octavo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** パッケージの依存の向きを確かめる。決まりは CLAUDE.md の「構成」にある */
class ArchitectureTest {
    @Test
    fun followsDependencyRules() {
        val sources = File("src").walk().filter { "Main" in it.path && it.extension == "kt" }.toList()

        assertTrue(sources.isNotEmpty())
        assertEquals(emptyList(), sources.flatMap { violations(it.path, it.readLines()) })
    }

    @Test
    fun findsViolations() {
        val imports = listOf("core.github.Session", "feature.login.LoginViewModel").map { "import $ROOT.$it" }

        assertEquals(emptyList(), violations("$SOURCES/feature/login/LoginScreen.kt", imports))
        assertEquals(1, violations("$SOURCES/feature/pull/PullScreen.kt", imports).size)
        assertEquals(1, violations("$SOURCES/core/design/Avatar.kt", imports).size)
        assertEquals(emptyList(), violations("$SOURCES/App.kt", imports))
    }

    /** 機能のパッケージは自分の機能だけを、共通の部品は共通の部品だけを参照する */
    private fun violations(
        path: String,
        lines: List<String>,
    ): List<String> {
        val area = path.substringAfter("dev/clomie/octavo/").split('/')
        val allowed =
            when (area.first()) {
                "feature" -> "$ROOT.feature.${area[1]}."
                "core" -> ""
                else -> return emptyList()
            }
        return lines
            .filter { it.startsWith("import $ROOT.feature.") }
            .filterNot { allowed.isNotEmpty() && it.startsWith("import $allowed") }
            .map { "$path: $it" }
    }

    private companion object {
        const val ROOT = "dev.clomie.octavo"
        const val SOURCES = "src/commonMain/kotlin/dev/clomie/octavo"
    }
}
