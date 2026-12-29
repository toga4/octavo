package dev.clomie.octavo

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.discussions.DiscussionDraft
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppContainerTest {
    /** アプリを終わらせても、書きかけを残す */
    @Test
    fun restoresDrafts() =
        runTest {
            val platform = FakePlatform { error("通信しない") }
            val discussion = DiscussionDraft(RepositoryRef("toga4", "octavo"), "題名", "本文")
            val closed = AppContainer(platform)
            closed.discussionDrafts.update { it.put(discussion) }

            val opened = AppContainer(platform)
            opened.restore()

            assertEquals(
                discussion,
                opened.discussionDrafts.state.value
                    .of(discussion.repository),
            )
        }
}
