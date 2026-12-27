package dev.clomie.octavo.feature.review

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReviewScreenTest {
    /** 書きかけの文を戻し、変えた文を保存できるように伝える */
    @Test
    fun continuesDraft() =
        runComposeUiTest {
            val performed = mutableListOf<ReviewAction>()
            val state = ReviewUiState(PullRequestRef("nagi", "web", 80), "head", text = "直して")
            setContent { OctavoTheme { ReviewScreen(state, performed::add, onClose = {}) } }

            onNodeWithContentDescription("Comment").assertTextEquals("直して", includeEditableText = true)
            onNodeWithContentDescription("Comment").performTextInput("ください")
            waitForIdle()

            assertEquals(ReviewAction.Write("直してください"), performed.last())
        }
}
