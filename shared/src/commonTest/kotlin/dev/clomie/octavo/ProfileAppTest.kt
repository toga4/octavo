package dev.clomie.octavo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.repository.repositorySummaryNode
import dev.clomie.octavo.feature.people.peopleResponse
import dev.clomie.octavo.feature.profile.ORGANIZATION_RESPONSE
import dev.clomie.octavo.feature.profile.calendarResponse
import dev.clomie.octavo.feature.profile.monthResponse
import dev.clomie.octavo.feature.profile.profileResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test
import kotlin.test.assertEquals

/** 利用者のページまでの、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class ProfileAppTest {
    private val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            respond(
                when {
                    request.url.encodedPath == "/login/device/code" -> {
                        CODE
                    }

                    request.url.encodedPath == "/login/oauth/access_token" -> {
                        answer
                    }

                    request.url.encodedPath != "/graphql" -> {
                        """{"email": null}"""
                    }

                    "followUser" in body -> {
                        followed(request.headers["Authorization"])
                    }

                    "defaultBranchRef" in body -> {
                        """{"data": {"repository": null}}"""
                    }

                    "viewer { __typename" in body -> {
                        profileResponse("toga4", root = "viewer")
                    }

                    """"login":"nagi"""" in body -> {
                        ORGANIZATION_RESPONSE
                    }

                    "repositoryOwner" in body -> {
                        profileResponse()
                    }

                    "starredRepositories(" in body -> {
                        STARS
                    }

                    "contributionCalendar" in body -> {
                        calendarResponse("2026-12-20" to 3)
                    }

                    "restrictedContributionsCount" in body -> {
                        monthResponse()
                    }

                    "followers(first: 50" in body -> {
                        peopleResponse("""{"login": "tanuki", "name": "たぬき"}""")
                    }

                    "viewerPermission" in body -> {
                        REPOSITORY
                    }

                    else -> {
                        """{"data": {"search": ${found()}}}"""
                    }
                },
            )
        }

    /** GitHub の画面でコードを入力した利用者の答え */
    private var answer = """{"error": "authorization_pending"}"""

    /** 前の版でログインしたトークンには、フォローの権限が無い。許可を足すと、見ていた画面で、押した操作が続く */
    @Test
    fun continuesAfterAddingScopes() =
        runComposeUiTest {
            openProfile()

            onNodeWithText("フォロー").performClick()
            waitForOne(hasText("ABCD-1234"))
            onNodeWithText("コピーして GitHub へ").performClick()
            assertEquals(listOf("ABCD-1234"), platform.copied)
            assertEquals(listOf("https://github.com/login/device"), platform.opened)
            answer = """{"access_token": "token-2"}"""

            waitForOne(hasText("フォロー中"))
            onNodeWithText("ABCD-1234").assertDoesNotExist()
            assertEquals("token-2", platform.tokenStore.credentials?.token)
        }

    /** 許可を足さずに閉じたら、今のログインを残して、見ていた画面に戻る */
    @Test
    fun keepsLoginWithoutNewScopes() =
        runComposeUiTest {
            openProfile()
            onNodeWithText("フォロー").performClick()
            waitForOne(hasText("ABCD-1234"))

            onNodeWithContentDescription("閉じる").performClick()

            waitForOne(hasText("GitHub での許可が足りない"))
            onNodeWithText("ABCD-1234").assertDoesNotExist()
            onNodeWithText("フォロー").assertExists()
            assertEquals("token-1", platform.tokenStore.token)
        }

    /** `token-1` には、フォローの権限が無い */
    private fun followed(authorization: String?): String =
        when (authorization) {
            "Bearer token-2" -> """{"data": {"followUser": {"clientMutationId": null}}}"""
            else -> MISSING_SCOPE
        }

    private fun ComposeUiTest.openProfile() {
        val container = AppContainer(platform)
        showApp(container)
        waitForOne(hasContentDescription("自分"))
        container.openLink("https://github.com/hana-k")
        waitForOne(hasText("フォロー"))
    }

    /** リポジトリの持ち主のページを開き、紹介の中の @ の付いた名前から、organization のページへ移る */
    @Test
    fun opensOwnerAndMention() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            waitForOne(hasContentDescription("自分"))
            container.openLink("https://github.com/hana-k/wrap")

            waitForOne(hasContentDescription("一覧の上に固定する"))
            onNodeWithText("hana-k/").performClick()
            waitForOne(hasText("花田 花"))
            onNodeWithContentDescription("nagi").performClick()
            waitForOne(hasText("静かな道具"))
            repeat(2) { onNodeWithContentDescription("戻る").performClick() }

            waitForOne(hasContentDescription("一覧の上に固定する"))
            assertEquals(emptyList(), platform.opened)
        }

    /** 下のタブに置いた自分のページには、戻るボタンの代わりに、設定のボタンがある */
    @Test
    fun opensOwnPage() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            waitForOne(hasContentDescription("自分"))

            onNodeWithContentDescription("自分").performClick()
            waitForOne(hasText("花田 花"))
            onNodeWithContentDescription("戻る").assertDoesNotExist()
            onNodeWithContentDescription("設定").performClick()

            waitForOne(hasText("ログアウト"))
        }

    /** フォロワーの数から一覧を開き、その中の人のページへ移る */
    @Test
    fun opensFollower() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            waitForOne(hasContentDescription("自分"))
            container.openLink("https://github.com/hana-k")
            waitForOne(hasText("花田 花"))

            onNode(hasText("フォロワー", substring = true)).performScrollTo().performClick()
            waitForOne(hasText("たぬき"))
            onNodeWithText("たぬき").performClick()
            waitForOne(hasText("花田 花"))
            onNodeWithContentDescription("戻る").performClick()

            waitForOne(hasText("たぬき"))
        }

    /** 概要の終わりにある活動から、リポジトリへ移る */
    @Test
    fun opensRepositoryFromActivity() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            waitForOne(hasContentDescription("自分"))
            container.openLink("https://github.com/hana-k")
            waitForOne(hasText("花田 花"))

            onNode(hasScrollToNodeAction() and VerticalScroll).performScrollToNode(hasText("コミット"))
            // コミットの数の行。同じリポジトリの PR の行は、押すと中身を並べる
            onNode(hasText("hana-k/wrap") and hasText("5")).performScrollTo().performClick()

            waitForOne(hasContentDescription("一覧の上に固定する"))
        }

    /** star の一覧のリンクから開き、並んだリポジトリへ移る */
    @Test
    fun opensStarredRepository() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            waitForOne(hasContentDescription("自分"))
            container.openLink("https://github.com/hana-k?tab=stars")

            waitForOne(hasText("tanuki/tiles"))
            onNodeWithText("tanuki/tiles").performClick()

            waitForOne(hasContentDescription("一覧の上に固定する"))
        }

    private companion object {
        /** タブを横に送るページではなく、その中の一覧 */
        val VerticalScroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        val STARS =
            """{"data": {"user": {"starredRepositories": ${nodes(repositorySummaryNode("tanuki/tiles"))}}}}"""
        const val CODE = """{"device_code": "d", "user_code": "ABCD-1234",
            "verification_uri": "https://github.com/login/device", "interval": 1}"""
        const val MISSING_SCOPE = """{"data": {"followUser": null},
            "errors": [{"type": "INSUFFICIENT_SCOPES", "message": "user:follow is required"}]}"""
        const val REPOSITORY = """{"data": {"repository": {"name": "wrap", "viewerPermission": "READ",
            "isArchived": false, "owner": {"__typename": "User", "login": "hana-k", "avatarUrl": "https://a/h"}}}}"""
    }
}
