package dev.clomie.octavo.core.label

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class LabelApiTest {
    private val sent = mutableListOf<String>()

    @Test
    fun readsEveryPage() =
        runTest {
            val labels = api().all(RepositoryRef("toga4", "octavo"))

            assertEquals(
                listOf(
                    Label("1", "bug", LabelColor.parse("d73a4a"), "動きが仕様と違う"),
                    Label("2", "ui", LabelColor.parse("d4c5f9"), description = null),
                ),
                labels,
            )
        }

    @Test
    fun addsAndRemoves() =
        runTest {
            val label = Label("1", "bug", color = null)

            api().set("issue", label, isOn = true)
            api().set("issue", label, isOn = false)

            assertContains(sent[0], "addLabelsToLabelable(input")
            assertContains(sent[0], """"input":{"labelableId":"issue","labelIds":["1"]}""")
            assertContains(sent[1], "removeLabelsFromLabelable(input")
            assertContains(sent[1], """"input":{"labelableId":"issue","labelIds":["1"]}""")
        }

    private suspend fun api() =
        LabelApi(
            fakeGitHub { body ->
                sent += body
                when {
                    "mutation" in body -> {
                        """{"data": {}}"""
                    }

                    """"after":"p2"""" in body -> {
                        page(nodes("""{"id": "2", "name": "ui", "color": "d4c5f9", "description": ""}"""))
                    }

                    else -> {
                        val bug = """{"id": "1", "name": "bug", "color": "d73a4a", "description": "動きが仕様と違う"}"""
                        page(nodes(bug, next = "p2"))
                    }
                }
            },
        )

    private fun page(labels: String) = """{"data": {"repository": {"labels": $labels}}}"""
}
