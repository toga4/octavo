package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.text.takeWhole

/** 画面に見せる、ブランチ・タグ・コミットの名前。コミットなら、先頭だけにする */
class Revision(
    val name: String,
    private val isTag: Boolean = false,
) {
    val isCommit: Boolean get() = Sha.matches(name)
    val label: String get() = if (isCommit) name.takeWhole(SHORT_SHA) else name
    val glyph: Glyph
        get() =
            when {
                isTag -> Glyph.Tag
                isCommit -> Glyph.Commit
                else -> Glyph.Branch
            }

    private companion object {
        val Sha = Regex("[0-9a-f]{40}")
        const val SHORT_SHA = 7
    }
}
