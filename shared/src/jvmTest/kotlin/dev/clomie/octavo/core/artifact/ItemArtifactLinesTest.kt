package dev.clomie.octavo.core.artifact

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ItemArtifactLinesTest {
    /** 前のコミットに添えたものだけを、今の変更を説明しているものと見分けられるようにする */
    @Test
    fun marksOnlyArtifactsOfOlderCommits() =
        runComposeUiTest {
            val sample = sampleArtifacts(PullRequestRef("toga4", "octavo", 42)).first()
            val artifacts =
                listOf("今の版" to "head", "前の版" to "old", "結び付けない版" to null).map { (name, commit) ->
                    sample.copy(name = name, commit = commit)
                }
            setContent {
                OctavoTheme { ItemArtifactLines(artifacts, onOpen = {}, headCommit = "head") }
            }

            val lines = onAllNodes(hasClickAction())
            lines[0].assertTextEquals("今の版")
            lines[1].assertTextEquals("前の版", "Outdated")
            lines[2].assertTextEquals("結び付けない版")
        }
}
