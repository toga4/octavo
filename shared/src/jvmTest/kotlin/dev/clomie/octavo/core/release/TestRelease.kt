package dev.clomie.octavo.core.release

import dev.clomie.octavo.core.download.RemoteFile
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import kotlin.time.Instant

/** 画面を描くときの見本 */
val TestRelease =
    Release(
        id = 7,
        ref = ReleaseRef(RepositoryRef("toga4", "octavo"), "v0.1.202"),
        title = "v0.1.202",
        kind = ReleaseKind.Latest,
        author = Actor("toga4", avatarUrl = null, isPerson = true),
        publishedAt = Instant.parse("2026-12-25T00:00:00Z"),
        sha = "bc0ed42abcdef",
        body =
            readMarkdown(
                "<h2>What's Changed</h2><ul><li>差分を開いている間に push があると、会話が違う行に付くのを直す " +
                    "<a href=\"https://github.com/toga4/octavo/pull/106\">#106</a></li>" +
                    "<li>マージを予約し、方法を選べる <a href=\"https://github.com/toga4/octavo/pull/107\">#107</a></li></ul>",
            ),
        files =
            listOf(
                ReleaseFile("octavo-0.1.202.apk", 11_600_000, 5, RemoteFile("release:22", emptyList(), "")),
                ReleaseFile("mapping-0.1.202.txt", 57_700_000, 2, RemoteFile("release:21", emptyList(), "")),
            ),
        sources =
            listOf(
                ReleaseFile("Source code (zip)", null, null, RemoteFile("zip", emptyList(), "")),
                ReleaseFile("Source code (tar.gz)", null, null, RemoteFile("tar", emptyList(), "")),
            ),
        reactions =
            Reactions(
                "RE_1",
                listOf(
                    Reaction(ReactionKind.Hooray, 3, isMine = true),
                    Reaction(ReactionKind.Rocket, 1, isMine = false),
                ),
                canReact = true,
                choices = ReactionKind.entries - ReactionKind.ThumbsDown - ReactionKind.Confused,
            ),
        canEdit = true,
    )
