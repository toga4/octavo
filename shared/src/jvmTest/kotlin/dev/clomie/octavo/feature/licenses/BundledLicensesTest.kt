package dev.clomie.octavo.feature.licenses

import dev.clomie.octavo.resources.Res
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue

/** ビルドが作った、ライセンスの一覧を確かめる */
class BundledLicensesTest {
    private val software =
        runBlocking {
            Json.decodeFromString<List<Software>>(Res.readBytes("files/licenses/software.json").decodeToString())
        }

    /** 配るときに添える決まりの文が、すべてアプリに入っている */
    @Test
    fun bundlesEveryText() =
        runBlocking {
            for (item in software) {
                assertTrue(item.texts.isNotEmpty(), item.name)
                item.texts.forEach { assertTrue(paragraphsOf(Res.readBytes(it).decodeToString()).size > 3, it) }
            }
        }

    /** 依存・npm から取り出すもの・書体の、どれも載せる */
    @Test
    fun listsEveryKind() {
        val names = software.map { it.name }

        listOf("io.ktor", "io.coil-kt.coil3", "org.slf4j", "Mermaid", "MathJax", "HackGen").forEach {
            assertContains(names, it)
        }
    }
}
