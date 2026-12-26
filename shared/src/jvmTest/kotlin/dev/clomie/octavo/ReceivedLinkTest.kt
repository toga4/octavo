package dev.clomie.octavo

import dev.clomie.octavo.core.github.GitHubLink
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** 画面を足したときにマニフェストへの追加を忘れると、ほかのアプリで押したリンクが、ブラウザで開く */
class ReceivedLinkTest {
    private val paths =
        listOf(
            "pull/42",
            "pull/42/files",
            "pull/42/checks",
            "pull/42/commits",
            "pull/42/commits/abc1234",
            "commit/abc1234",
            "commit/abc1234/checks",
            "commits/main/src",
            "issues/7",
            "issues",
            "blob/main/a.kt",
            "tree/main/src",
            "releases/tag/v1",
            "actions/runs/5000",
            "actions/runs/5000/job/11",
        )

    private val patterns =
        Regex("""pathAdvancedPattern="([^"]+)"""")
            .findAll(File("../androidApp/src/main/AndroidManifest.xml").readText())
            .map { Regex(it.groupValues[1]) }
            .toList()

    @Test
    fun receivesEveryLinkWithScreen() =
        assertEquals(emptyList(), paths.filterNot { path -> patterns.any { it.matches("/toga4/octavo/$path") } })

    /** 見せる画面の無い URL を受け取ると、ブラウザで開けなくなる */
    @Test
    fun leavesOthersToBrowser() {
        val others =
            listOf("/login/device", "/settings/tokens", "/toga4", "/toga4/octavo/settings", "/toga4/octavo/wiki")

        assertEquals(emptyList(), others.filter { path -> patterns.any { it.matches(path) } })
    }

    /** [paths] が、画面のある URL の種類をすべて含む */
    @Test
    fun coversEveryKindOfLink() {
        // 利用者のページは、GitHub の案内のページと見分けられないため、共有メニューからだけ開く
        val excluded = setOf(GitHubLink.Profile::class, GitHubLink.People::class, GitHubLink.Unsupported::class)
        val expected = leavesOf(GitHubLink::class.java) - excluded.map { it.java }.toSet()

        assertEquals(expected, paths.map { GitHubLink.of("https://github.com/toga4/octavo/$it").javaClass }.toSet())
    }

    private fun leavesOf(type: Class<*>): Set<Class<*>> =
        type.permittedSubclasses?.flatMapTo(mutableSetOf()) { leavesOf(it) } ?: setOf(type)
}
