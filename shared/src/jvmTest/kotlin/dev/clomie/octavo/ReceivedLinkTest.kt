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
            "pull/42/files/0123abc..abc1234",
            "pull/42/changes/0123abc..abc1234",
            "pull/42/checks",
            "pull/42/artifacts",
            "pull/42/artifacts/1",
            "pull/42/commits",
            "pull/42/commits/abc1234",
            "commit/abc1234",
            "commit/abc1234/checks",
            "commits/main/src",
            "compare/main...topic",
            "compare/0123abc..abc1234",
            "compare/v1.0...v1.1",
            "compare/v0.1.335...v0.1.337",
            "issues/7",
            "issues/7/artifacts/1",
            "issues",
            "discussions",
            "projects",
            "discussions/7",
            "blob/main/a.kt",
            "tree/main/src",
            "releases/tag/v1",
            "pkgs/container/octavo",
            "actions",
            "actions/workflows/ci.yaml",
            "actions/runs/5000",
            "actions/runs/5000/job/11",
        )

    private val patterns =
        Regex("""pathAdvancedPattern="([^"]+)"""")
            .findAll(File("../androidApp/src/main/AndroidManifest.xml").readText())
            // Android は、`+` で読んだ文字を後から戻さない。戻さない書き方に変えて、同じ結果にする
            .map { Regex(it.groupValues[1].replace("+", "++")) }
            .toList()

    @Test
    fun receivesEveryLinkWithScreen() =
        assertEquals(emptyList(), paths.filterNot { path -> patterns.any { it.matches("/toga4/octavo/$path") } })

    @Test
    fun receivesProjects() {
        val paths =
            listOf("orgs", "users").flatMap { kind ->
                listOf("", "/1", "/1/", "/1/views/2", "/1/views/2/").map { "/$kind/toga4/projects$it" }
            }

        assertEquals(emptyList(), paths.filterNot { path -> patterns.any { it.matches(path) } })
        assertEquals(emptyList(), paths.filter { GitHubLink.of("https://github.com$it") is GitHubLink.Unsupported })
    }

    @Test
    fun receivesPackages() {
        val paths =
            listOf("/orgs/toga4/packages", "/orgs/toga4/packages/npm/package/octavo") +
                listOf(
                    "/users/toga4/packages/container/package/octavo%2Fci",
                    "/toga4/octavo/pkgs/container/octavo%2Fci",
                )

        // Android は、記号に直した文字を、元に戻してから比べる
        val received = paths.map { it.replace("%2F", "/") }
        assertEquals(emptyList(), received.filterNot { path -> patterns.any { it.matches(path) } })
        assertEquals(emptyList(), paths.filter { GitHubLink.of("https://github.com$it") is GitHubLink.Unsupported })
    }

    /** 見せる画面の無い URL を受け取ると、ブラウザで開けなくなる */
    @Test
    fun leavesOthersToBrowser() {
        val others =
            listOf("/login/device", "/settings/tokens", "/toga4", "/toga4/octavo/settings", "/toga4/octavo/wiki") +
                // リポジトリの名前が分からない
                listOf("/orgs/toga4/discussions/7", "/orgs/toga4/discussions") +
                listOf("/toga4/octavo/compare/topic", "/toga4/octavo/actions/workflows/ci.yaml/badge.svg")

        assertEquals(emptyList(), others.filter { path -> patterns.any { it.matches(path) } })
    }

    /** `orgs` だけを除き、似た名前の持ち主のものは受け取る */
    @Test
    fun receivesDiscussionsOfEveryOwner() {
        val owners = listOf("a", "org", "orgz", "orbs", "oogs", "args", "orgs-x", "toga4")
        val paths = owners.flatMap { listOf("", "/7", "/7/").map { rest -> "/$it/octavo/discussions$rest" } }

        assertEquals(emptyList(), paths.filterNot { path -> patterns.any { it.matches(path) } })
    }

    /** [paths] が、画面のある URL の種類をすべて含む */
    @Test
    fun coversEveryKindOfLink() {
        // 利用者とリポジトリのページは、GitHub の案内や設定のページと見分けられないため、共有メニューからだけ開く
        val excluded =
            setOf(
                GitHubLink.Profile::class,
                GitHubLink.People::class,
                GitHubLink.Repository::class,
                // リポジトリの中に無く、receivesProjects で確かめる
                GitHubLink.Project::class,
                GitHubLink.Unsupported::class,
            )
        val expected = leavesOf(GitHubLink::class.java) - excluded.map { it.java }.toSet()

        assertEquals(expected, paths.map { GitHubLink.of("https://github.com/toga4/octavo/$it").javaClass }.toSet())
    }

    private fun leavesOf(type: Class<*>): Set<Class<*>> =
        type.permittedSubclasses?.flatMapTo(mutableSetOf()) { leavesOf(it) } ?: setOf(type)
}
