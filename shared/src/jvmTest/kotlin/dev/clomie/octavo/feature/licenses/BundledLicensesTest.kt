package dev.clomie.octavo.feature.licenses

import dev.clomie.octavo.resources.Res
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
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

    /** npm から取り出してアプリに入れるものは、依存の一覧に無いため、手で足している */
    @Test
    fun listsEveryNpmPackage() {
        val packages = Json.parseToJsonElement(File("../config/npm/package.json").readText()).jsonObject
        val versions = software.associate { it.name to it.version }

        packages.getValue("dependencies").jsonObject.forEach { (name, version) ->
            assertEquals(version.jsonPrimitive.content, versions[name], name)
        }
    }
}
