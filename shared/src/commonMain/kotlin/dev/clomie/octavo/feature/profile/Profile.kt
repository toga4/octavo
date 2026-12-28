package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.repository.Language
import dev.clomie.octavo.core.repository.RepositorySummary
import kotlin.time.Instant

/** 利用者か organization のページ */
data class Profile(
    /** GraphQL の node ID */
    val id: String,
    val actor: Actor,
    /** 本人が登録した名前 */
    val name: String?,
    val about: About,
    val crowd: Crowd,
    /** 所属する organization。organization のページでは空になる */
    val organizations: List<Actor>,
    val showcase: Showcase,
    val counts: Counts = Counts(),
    /** ログインしている利用者のページ */
    val isViewer: Boolean = false,
    /** ログインしている利用者がフォローしている */
    val isFollowed: Boolean = false,
) {
    val isOrganization: Boolean get() = crowd is Crowd.Members

    /** フォローするか、フォローをやめた後のページ */
    internal fun followed(isOn: Boolean): Profile {
        if (isOn == isFollowed) return this
        val change = if (isOn) 1 else -1
        return copy(
            isFollowed = isOn,
            crowd = if (crowd is Crowd.Follows) crowd.copy(followers = crowd.followers + change) else crowd,
        )
    }

    internal val tabs: List<ProfileTab>
        get() = ProfileTab.entries.filter { !isOrganization || it != ProfileTab.Stars }

    internal fun count(tab: ProfileTab): Int? =
        when (tab) {
            ProfileTab.Overview, ProfileTab.Projects, ProfileTab.Packages -> null
            ProfileTab.Repositories -> counts.repositories
            ProfileTab.Stars -> counts.stars
        }
}

/** タブに並ぶものの数 */
data class Counts(
    val repositories: Int = 0,
    val stars: Int = 0,
)

/** 本人が書いた紹介 */
data class About(
    val pronouns: String? = null,
    val status: ProfileStatus? = null,
    val bio: List<MarkdownBlock> = emptyList(),
    /** 会社。organization のリンクを含むことがある */
    val company: List<MarkdownBlock> = emptyList(),
    val location: String? = null,
    val links: List<ProfileLink> = emptyList(),
    /** GitHub が、organization の Web のドメインを確かめた */
    val isVerified: Boolean = false,
)

/** 本人が決めた、今の状態 */
data class ProfileStatus(
    /** 絵文字。organization が用意した画像のこともある */
    val emoji: List<MarkdownBlock>,
    val message: String?,
    /** 返事が遅くなることを伝えている */
    val isBusy: Boolean,
)

data class ProfileLink(
    val text: String,
    val url: String,
) {
    val isMail: Boolean get() = url.startsWith(MAIL_SCHEME)

    companion object {
        private const val MAIL_SCHEME = "mailto:"

        /** [address] にメールを書くリンク */
        fun mail(address: String) = ProfileLink(address, MAIL_SCHEME + address)
    }
}

/** ページの持ち主とつながる人の数 */
sealed interface Crowd {
    data class Follows(
        val followers: Int,
        val following: Int,
    ) : Crowd

    /** organization のメンバー。所属していなければ、公開しているメンバーだけを数える */
    data class Members(
        val count: Int,
    ) : Crowd
}

/** 上に並べて見せるもの。[isPinned] でなければ、GitHub が選んだ、よく見られるリポジトリである */
data class Showcase(
    val isPinned: Boolean,
    val items: List<ShowcaseItem>,
)

sealed interface ShowcaseItem {
    data class Repository(
        val summary: RepositorySummary,
    ) : ShowcaseItem

    data class Gist(
        /** 初めのファイルの名前 */
        val title: String,
        val description: String?,
        val language: Language?,
        val stars: Int,
        val updatedAt: Instant,
        val url: String,
    ) : ShowcaseItem
}

/** ページの骨組みより後に読むもの */
data class ProfileExtras(
    val readme: ProfileReadme?,
    /** 公開しているメールアドレス */
    val email: String?,
)

data class ProfileReadme(
    val document: Document,
    /** ファイルの URL */
    val url: String,
    /** `リポジトリの名前/パス` */
    val label: String,
)
