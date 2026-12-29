package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** 会話の見本。新しい順に並べ、コードへのコメント・解決した会話・レビューに添えた文を含む */
internal object TalkSamples {
    val now = Instant.parse("2026-01-10T00:00:00Z")
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val ren = Actor("ren-m", avatarUrl = null, isPerson = true)
    private val me = Actor("toga4", avatarUrl = null, isPerson = true)
    private val bot = Actor("github-actions", avatarUrl = null, isPerson = false)

    val talks =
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
                posts =
                    listOf(
                        post(ren, 1.hours, "下限も決めておきませんか?"),
                        post(me, 50.minutes, "9 を下限にしました。").copy(anchor = "discussion_r2"),
                    ),
                place = place("DisplaySettings.kt", 9..9, "    val codeSize: Int = 11,"),
                isResolved = true,
                canReply = true,
                canResolve = true,
            ),
            Talk(id = "5", posts = listOf(post(bot, 8.minutes, "確認用の APK を作りました。"))),
            Talk(
                id = "6",
                posts =
                    listOf(
                        post(hana, 12.minutes, "横送りでも行番号が残るので、読みやすくなりました。")
                            .copy(verdict = Reviewer.State.Approved),
                    ),
            ),
        ).sortedByDescending { it.updatedAt }

    /** 変更の提案の付いた会話 */
    val suggestion =
        Talk(
            id = "suggestion",
            posts =
                listOf(
                    post(
                        hana,
                        5.minutes,
                        "<p>1 つの式にまとめませんか?</p>" +
                            suggested(
                                removed = listOf("    var columns = 0", "    for (char in this) columns += char.width"),
                                added = listOf("    val columns = sumOf { it.width }"),
                            ),
                    ),
                ),
            place = place("LineWrap.kt", 5..6, "    var columns = 0", "    for (char in this) columns += char.width"),
            canReply = true,
            canResolve = true,
            canApply = true,
        )

    /** GitHub が、変更の提案から作る HTML */
    private fun suggested(
        removed: List<String>,
        added: List<String>,
    ): String {
        fun rows(
            lines: List<String>,
            kind: String,
        ) = lines.joinToString("") { """<tr><td class="blob-num"></td><td class="blob-code-$kind">$it</td></tr>""" }
        return """<div class="js-suggested-changes-blob"><table>""" +
            rows(removed, "deletion") + rows(added, "addition") + "</table></div>"
    }

    /** 差分の見本 (`DiffSamples`) の行に付いた会話 */
    val inDiff =
        listOf(
            Talk(
                id = "outdated",
                posts = listOf(post(ren, 3.hours, "この行は、もう要らないのでは?")),
                place = place("DiffLine.kt", 40..41, "    val old = line.copy()", "    draw(old)", line = null),
                canReply = true,
                canResolve = true,
            ),
            Talk(
                id = "resolved",
                posts =
                    listOf(post(ren, 2.hours, "省略できる引数にしませんか?"), post(me, 1.hours, "呼び出し側で必ず選ばせます。")),
                place = place("DiffLine.kt", 21..21, "    display: LineDisplay,"),
                isResolved = true,
                canReply = true,
                canResolve = true,
            ),
            Talk(
                id = "line",
                posts =
                    listOf(
                        post(hana, 40.minutes, "選んだ行は、追加か削除かが色で分からなくなりませんか?"),
                        post(
                            me,
                            32.minutes,
                            "行番号の列の色で分かるようにします。",
                            Reaction(ReactionKind.ThumbsUp, 1, isMine = false),
                        ),
                    ),
                place = place("DiffLine.kt", 62..62, "    selected -> Palette.mark"),
                canReply = true,
                canResolve = true,
            ),
            Talk(
                id = "gap",
                posts = listOf(post(hana, 20.minutes, "ここも <code>hanging</code> を使えますか?")),
                place = place("DiffLine.kt", 45..45, "    val indent = line.indent"),
                canReply = true,
                canResolve = true,
            ),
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
        DeletableComment(DeletableComment.Kind.Review, "$age").takeIf { author == me },
        isMine = author == me,
    )

    private fun place(
        name: String,
        lines: IntRange,
        vararg code: String,
        side: DiffSide = DiffSide.After,
        line: Int? = lines.last,
    ) = TalkPlace(DiffPosition("app/src/ui/diff/$name", side, line), lines, code.toList())
}
