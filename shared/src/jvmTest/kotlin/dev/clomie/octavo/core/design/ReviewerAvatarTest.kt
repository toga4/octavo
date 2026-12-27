package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.Reviewer
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ReviewerAvatarTest {
    /** 色と形を見られないときも、レビューの結果が分かる */
    @Test
    fun describesReviewResult() =
        runComposeUiTest {
            setContent {
                OctavoTheme {
                    Row {
                        Reviewer.State.entries.forEach {
                            ReviewerAvatar(Reviewer(Actor(it.name, avatarUrl = null, isPerson = true), it), 20.dp)
                        }
                    }
                }
            }

            onNodeWithContentDescription("Pending").assertExists()
            onNodeWithContentDescription("Approved by Approved").assertExists()
            onNodeWithContentDescription("Changes requested by ChangesRequested").assertExists()
        }
}
