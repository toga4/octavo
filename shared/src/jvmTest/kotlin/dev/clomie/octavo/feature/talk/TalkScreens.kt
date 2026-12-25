package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class TalkScreens {
    @Test
    fun unresolved() = render("talk-unresolved", TalkTab.Unresolved, talks)

    @Test
    fun all() = render("talk-all", TalkTab.All, talks)

    @Test
    fun light() = render("talk-light", TalkTab.All, talks, darkTheme = false)

    @Test
    fun resolved() = render("talk-resolved", TalkTab.Unresolved, talks.filterNot { it.isUnresolved })

    private fun render(
        name: String,
        tab: TalkTab,
        talks: List<Talk>,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        TalkScreen(
            state = TalkUiState(PullRequestRef("toga4", "octavo", 42), talks),
            onRefresh = {},
            onBack = {},
            onOpenDiff = {},
            onPerform = {},
            actions = MarkdownActions(onCopy = {}, onReload = {}, diagramRenderer = null),
            initialTab = tab,
            now = now,
        )
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val ren = Actor("ren-m", avatarUrl = null, isPerson = true)
    private val me = Actor("toga4", avatarUrl = null, isPerson = true)
    private val bot = Actor("github-actions", avatarUrl = null, isPerson = false)

    private val talks =
        listOf(
            Talk(
                id = "1",
                posts =
                    listOf(
                        post(hana, 2.hours, "横送りで開いたとき、ファイル名の行も一緒に動きますか?"),
                    ),
            ),
            Talk(
                id = "2",
                posts = listOf(post(ren, 1.hours, "ここで毎回 <code>filter</code> すると、ファイルが多い PR で重くなりそうです。")),
                place = place("DiffList.kt", 88..88, "        val shown = files.filter { it.group in openGroups }"),
                canReply = true,
                canResolve = true,
            ),
            Talk(
                id = "3",
                posts =
                    listOf(
                        post(hana, 40.minutes, "選んだ行は、追加か削除かが色で分からなくなりませんか?"),
                        post(
                            me,
                            30.minutes,
                            "<p>行番号の列で分かるようにします。</p><ul><li>追加は <code>+</code></li><li>削除は <code>−</code></li></ul>",
                        ),
                    ),
                place =
                    place(
                        "DiffLine.kt",
                        61..63,
                        "    private fun rowColor(kind: LineKind) = when {",
                        "        selected -> Palette.mark",
                        "    }",
                        side = DiffSide.Before,
                    ),
                canReply = true,
                canResolve = true,
            ),
            Talk(
                id = "4",
                posts = listOf(post(ren, 1.hours, "下限も決めておきませんか?"), post(me, 50.minutes, "9 を下限にしました。")),
                place = place("DisplaySettings.kt", 9..9, "    val codeSize: Int = 11,"),
                isResolved = true,
                canReply = true,
                canResolve = true,
            ),
            Talk(id = "5", posts = listOf(post(bot, 8.minutes, "確認用の APK を作りました。"))),
        )

    private fun post(
        author: Actor,
        age: Duration,
        body: String,
    ) = Post(author, now - age, readMarkdown(body))

    private fun place(
        name: String,
        lines: IntRange,
        vararg code: String,
        side: DiffSide = DiffSide.After,
    ) = TalkPlace(DiffPosition("app/src/ui/diff/$name", side, lines.last), lines, code.toList())
}
