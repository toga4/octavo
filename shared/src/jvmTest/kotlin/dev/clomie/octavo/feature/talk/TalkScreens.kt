package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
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

    @Test
    fun reactionMenu() =
        render(
            "talk-reaction-menu",
            TalkTab.Unresolved,
            talks,
            interact = {
                down(REACTION_X, REACTION_Y)
                advance(32)
                up(REACTION_X, REACTION_Y)
                advance(480)
            },
        )

    /** 自分のコメントを直す入力欄 */
    @Test
    fun editing() {
        val mine = talks.flatMap { it.posts }.first { it.isMine }
        val text = SourceText(title = null, "行番号の列で分かるようにします。\n\n- 追加は `+`\n- 削除は `−`")
        render("talk-editing", TalkTab.Unresolved, talks, opened = OpenedSource(mine.editableBody!!, text))
    }

    private fun render(
        name: String,
        tab: TalkTab,
        talks: List<Talk>,
        opened: OpenedSource? = null,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        TalkScreen(
            state = TalkUiState(PullRequestRef("toga4", "octavo", 42), talks, opened = opened),
            onRefresh = {},
            onBack = {},
            onOpenDiff = {},
            onPerform = {},
            actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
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
                posts =
                    listOf(
                        post(
                            ren,
                            1.hours,
                            "ここで毎回 <code>filter</code> すると、ファイルが多い PR で重くなりそうです。",
                            Reaction(ReactionKind.ThumbsUp, 2, isMine = true),
                            Reaction(ReactionKind.Eyes, 1, isMine = false),
                        ),
                    ),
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
        vararg reactions: Reaction,
    ) = Post(
        author,
        now - age,
        readMarkdown(body),
        Reactions("$author $age", reactions.toList(), canReact = true),
        EditableBody(EditableBody.Kind.ReviewComment, "$age"),
        isMine = author == me,
    )

    private fun place(
        name: String,
        lines: IntRange,
        vararg code: String,
        side: DiffSide = DiffSide.After,
    ) = TalkPlace(DiffPosition("app/src/ui/diff/$name", side, lines.last), lines, code.toList())

    private companion object {
        /** 初めのコメントの、リアクションのボタンの位置 */
        const val REACTION_X = 151f
        const val REACTION_Y = 183f
    }
}
