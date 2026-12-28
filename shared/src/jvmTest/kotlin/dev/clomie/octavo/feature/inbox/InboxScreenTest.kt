package dev.clomie.octavo.feature.inbox

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.Triage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class InboxScreenTest {
    private val opened = mutableListOf<String>()
    private val uriHandler =
        object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }

    private val now = Instant.parse("2026-12-26T03:00:00Z")
    private var state by mutableStateOf(InboxUiState(Inbox(listOf(item("1", isUnread = true), item("2")))))
    private val performed = mutableListOf<InboxAction>()

    @Test
    fun marksReadBySwipingRight() =
        runComposeUiTest {
            showInbox()

            swipe("題名 1", by = 200f)

            assertEquals(listOf<InboxAction>(InboxAction.MarkRead(setOf("1"))), performed)
        }

    @Test
    fun finishesBySwipingLeft() =
        runComposeUiTest {
            showInbox()

            swipe("題名 1", by = -200f)

            assertEquals(listOf<InboxAction>(InboxAction.Finish(setOf("1"))), performed)
        }

    /** 設定で選んだ操作をする。左右に同じ操作も選べる */
    @Test
    fun swipesAsChosen() =
        runComposeUiTest {
            state = state.copy(swipes = InboxSwipes(right = Triage.Unsubscribe, left = Triage.Unsubscribe))
            showInbox()

            swipe("題名 1", by = 200f)
            swipe("題名 2", by = -200f)

            assertEquals(
                listOf<InboxAction>(InboxAction.Unsubscribe(setOf("1")), InboxAction.Unsubscribe(setOf("2"))),
                performed,
            )
        }

    /** 少しだけ滑らせて離したときと、既読の行を右へ滑らせたときは、何も起きない */
    @Test
    fun ignoresOtherSwipes() =
        runComposeUiTest {
            showInbox()

            swipe("題名 1", by = 70f)
            swipe("題名 1", by = -70f)
            swipe("題名 2", by = 200f)

            assertEquals(emptyList(), performed)
        }

    /** 読み上げを使っていると、行を滑らせられない */
    @Test
    fun offersSwipesToScreenReader() =
        runComposeUiTest {
            showInbox()

            onNodeWithText("題名 1").performCustomAccessibilityActionWithLabel("Done")

            assertEquals(listOf<InboxAction>(InboxAction.Finish(setOf("1"))), performed)
        }

    /** 長く押して選び始める。選んでいる間は、押しても開かずに選び、滑らせても片付けない */
    @Test
    fun selectsRows() =
        runComposeUiTest {
            showInbox()
            onNodeWithText("題名 2").performTouchInput { longClick() }
            onNodeWithText("Mark as read").assertIsNotEnabled()
            onNodeWithText("題名 1").performClick()
            swipe("題名 1", by = -200f)
            assertEquals(emptyList(), performed)

            onNodeWithText("2 selected").assertExists()
            onNodeWithText("Unsubscribe").performClick()

            assertEquals(listOf<InboxAction>(InboxAction.Unsubscribe(setOf("1", "2"))), performed)
            onNodeWithContentDescription("Clear selection").performClick()
            onNodeWithText("Unsubscribe").assertDoesNotExist()
        }

    /** 完了にしたものは、滑らせても何も起きず、長く押しても選ばずに開く */
    @Test
    fun onlyOpensDone() =
        runComposeUiTest {
            state =
                state.copy(done = PagedList(listOf(item("9")), nextPage = null), filter = InboxFilter(InboxBox.Done))
            showInbox()

            swipe("題名 9", by = 150f)
            swipe("題名 9", by = -150f)
            assertEquals(emptyList(), opened)
            onNodeWithText("題名 9").performTouchInput { longClick() }
            waitForIdle()

            assertEquals(listOf(""), opened)
            assertEquals(emptyList(), performed)
            assertEquals(emptySet(), state.selected)
        }

    private fun ComposeUiTest.swipe(
        title: String,
        by: Float,
    ) {
        onNodeWithText(title).performTouchInput {
            // 初めの少しの動きは、横に滑らせているかを見分けるために使う
            val distance = by.dp.toPx() + if (by > 0) viewConfiguration.touchSlop else -viewConfiguration.touchSlop
            swipe(center, center.copy(x = center.x + distance))
        }
        waitForIdle()
    }

    private fun ComposeUiTest.showInbox() =
        setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                OctavoTheme { Shown() }
            }
        }

    @Composable
    private fun Shown() {
        InboxScreen(
            state,
            onPerform = {
                when (it) {
                    is InboxAction.Selecting -> {
                        state = state.select(it)
                    }

                    is InboxAction.Show -> {}

                    else -> {
                        performed += it
                    }
                }
            },
            onRefresh = {},
            home = HomeActions(onSearch = {}, onOpenSettings = {}),
            Modifier.size(412.dp, 600.dp),
            now,
        )
    }

    private fun item(
        id: String,
        isUnread: Boolean = false,
    ) = InboxItem(
        id,
        InboxSubject(RepositoryRef("nagi", "web"), SubjectKind.Pull, "題名 $id", id.toLong(), ""),
        Actor("nagi", avatarUrl = null, isPerson = false),
        "mention",
        isUnread,
        now,
    )
}
