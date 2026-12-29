package dev.clomie.octavo

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.code.CodeHit
import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.BranchView
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.feature.profile.ProfileTab
import dev.clomie.octavo.feature.pull.PullTab
import dev.clomie.octavo.feature.pull.PullView
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.search.SearchKind
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclassesOfSealed

/** 画面の場所。アプリを閉じても開いていた画面に戻れるように、保存できる値だけを持つ */
@Serializable
sealed interface Route : NavKey {
    /** この画面が見せているリポジトリ。無ければ null */
    val repository: RepositoryRef? get() = null

    /** PR・Issue・リポジトリの一覧。前の版が端末に保存した画面の場所を読めるように、名前を変える前の名前で保存する */
    @Serializable
    @SerialName("dev.clomie.octavo.Route.Pulls")
    data object Home : Route

    @Serializable
    data class Pull(
        val ref: PullRequestRef,
        /** 初めに見せるタブ */
        val view: PullView = PullView(),
    ) : Route {
        override val repository get() = ref.repository

        constructor(ref: PullRequestRef, place: DiffPlace) : this(ref, PullView(PullTab.Diff, place))
    }

    /** PR の画面から開く、同じ PR の別の画面 */
    @Serializable
    sealed interface InPull : Route {
        val ref: PullRequestRef
        override val repository get() = ref.repository
    }

    @Serializable
    data class Checks(
        override val ref: PullRequestRef,
    ) : InPull

    @Serializable
    data class Review(
        override val ref: PullRequestRef,
        /** 開く前に見ていたコミット */
        val commit: String,
    ) : InPull

    /** コピーしたコメントがどう直ったか */
    @Serializable
    data class Recheck(
        override val ref: PullRequestRef,
    ) : InPull

    /** 前の版にあった、PR の 1 つの面だけの画面。端末に残っている場所を読むために残し、代わりに [current] を見せる */
    @Serializable
    sealed interface Former : Route {
        val current: Pull
        override val repository get() = current.repository
    }

    @Serializable
    data class Diff(
        val ref: PullRequestRef,
        val target: DiffPosition? = null,
        val commit: String? = null,
        val showsCommits: Boolean = false,
    ) : Former {
        override val current get() = Pull(ref, DiffPlace(target, commit, showsCommits))
    }

    @Serializable
    data class Talk(
        val ref: PullRequestRef,
    ) : Former {
        override val current get() = Pull(ref, PullView(PullTab.Activity))
    }

    @Serializable
    data class Commits(
        val ref: PullRequestRef,
    ) : Former {
        override val current get() = Pull(ref, DiffPlace(showsCommits = true))
    }

    @Serializable
    data class Commit(
        val ref: PullRequestRef,
        val sha: String,
        val target: DiffPosition? = null,
    ) : Former {
        override val current get() = Pull(ref, DiffPlace(target, sha))
    }

    @Serializable
    data class Issue(
        val ref: IssueRef,
        /** 初めに見せる文か出来事 */
        val anchor: ItemAnchor? = null,
    ) : Route {
        override val repository get() = ref.repository
    }

    /** Issue か PR に添えた artifact */
    @Serializable
    data class ItemArtifact(
        val ref: ItemArtifactRef,
    ) : Route {
        override val repository get() = ref.item.repository
    }

    @Serializable
    data class Discussion(
        val ref: DiscussionRef,
        /** 初めに見せる文 */
        val anchor: ItemAnchor? = null,
    ) : Route {
        override val repository get() = ref.repository
    }

    /** リポジトリの中の画面 */
    @Serializable
    sealed interface InRepository : Route {
        override val repository: RepositoryRef
    }

    /** リポジトリの 1 つのコミットの差分 */
    @Serializable
    data class RepositoryCommit(
        override val repository: RepositoryRef,
        val sha: String,
        /** 初めに見せる場所 */
        val target: DiffPosition? = null,
        /** リンクが指す場所 */
        val anchor: DiffAnchor? = null,
    ) : InRepository

    /** リポジトリの 1 つのコミットの、CI の結果 */
    @Serializable
    data class CommitChecks(
        override val repository: RepositoryRef,
        val sha: String,
    ) : InRepository

    /** 2 つの版を比べた差分 */
    @Serializable
    data class Comparison(
        override val repository: RepositoryRef,
        /** 比べるコミット・ブランチ・タグの名前 */
        val before: String,
        val after: String,
        /** 2 つの版を直接比べる。false なら、2 つが分かれた所から [after] までの変更を見せる */
        val isDirect: Boolean = false,
        /** この PR の、force push の前と後を比べる */
        val pull: PullRequestRef? = null,
        /** リンクが指す場所 */
        val anchor: DiffAnchor? = null,
    ) : InRepository

    /** 新しい PR を書く画面 */
    @Serializable
    data class NewPull(
        override val repository: RepositoryRef,
        /** 取り込む先のブランチ。null なら、既定のブランチ */
        val base: String? = null,
        /** 取り込んでもらうブランチ。null なら、最近 push したブランチを初めに選ぶ */
        val head: String? = null,
        /** リンクが決めている題名と本文 */
        val title: String? = null,
        val body: String? = null,
    ) : InRepository

    /**
     * 押して一覧を開いたラベル。
     *
     * 同じ場所の画面は、重ねても 1 つの状態を使う。
     * 別の PR・Issue・Discussion から開いた一覧が、前の一覧で変えた絞り込みを引き継がないように、押した所の [number] で見分ける。
     */
    @Serializable
    data class PressedLabel(
        val label: Label,
        val number: Int,
    )

    /** リポジトリの中のタブ */
    @Serializable
    data class Repository(
        val ref: RepositoryRef,
        /** コードのタブで初めに見せる場所。null なら、既定のブランチの根 */
        val target: CodePlace? = null,
        /** 初めに見せるタブ。概要のタブが無かった版は、コードのタブで開いたフォルダーを、タブを書かずに保存した */
        val tab: RepositoryTab = if (target == null) RepositoryTab.Overview else RepositoryTab.Code,
        /** Actions のタブの一覧を、初めに絞る条件 */
        val runs: RunQuery = RunQuery(),
        /** Issues・PRs・Discussions のタブの一覧を、初めに絞るラベル */
        val pressed: PressedLabel? = null,
        /** 概要のタブで初めに見せる、README の中の見出し */
        val heading: String? = null,
    ) : InRepository {
        override val repository get() = ref
    }

    /** リポジトリの中の 1 つのファイル */
    @Serializable
    data class File(
        val place: CodePlace,
        /** 読むコミット。null なら、[place] の版が今指すコミット */
        val commit: String? = null,
        /** 初めに選んで見せる行 */
        val lines: LineRange? = null,
        /** 行ごとに、最後に変えたコミットを見せる */
        val isBlame: Boolean = false,
        /** 選ばずに、初めに見せる行 */
        val line: Int? = null,
        /** 印を付けて見せる、コードの名前 */
        val name: String? = null,
        /** [line] の [name] の、定義と参照元を見せる */
        val showsUsages: Boolean = false,
        /** 初めに見せる、検索で見つけた所 */
        val hit: CodeHit? = null,
        /** 初めに見せる、文書の中の見出し */
        val heading: String? = null,
    ) : InRepository {
        override val repository get() = place.repository
    }

    @Serializable
    data class Branches(
        override val repository: RepositoryRef,
        /** 初めに並べるもの */
        val view: BranchView = BranchView.All,
    ) : InRepository

    /** ファイルかフォルダーを変えたコミットの一覧 */
    @Serializable
    data class History(
        val place: CodePlace,
    ) : InRepository {
        override val repository get() = place.repository
    }

    @Serializable
    data class Release(
        val ref: ReleaseRef,
    ) : InRepository {
        override val repository get() = ref.repository
    }

    /** Release を書く画面 */
    @Serializable
    data class ReleaseEditor(
        override val repository: RepositoryRef,
        /** 書き換える Release の番号。null なら、新しく作る */
        val id: Long? = null,
        /** [id] があれば、GitHub から読み終えるまで見せる */
        val tag: String? = null,
        /** 新しいタグを付けるブランチ */
        val target: String? = null,
        val title: String? = null,
        val body: String? = null,
    ) : InRepository

    /** GitHub Actions の 1 回の実行 */
    @Serializable
    data class Run(
        val ref: RunRef,
        /** 初めに見せる回。null なら最後の回 */
        val attempt: Int? = null,
    ) : InRepository {
        override val repository get() = ref.repository
    }

    /** 実行の中の 1 つのジョブと、そのログ */
    @Serializable
    data class Job(
        val ref: JobRef,
    ) : InRepository {
        override val repository get() = ref.run.repository
    }

    /** 利用者か organization と、それが持つもの */
    @Serializable
    sealed interface OfOwner : Route

    /** 利用者か organization のページ */
    @Serializable
    data class Profile(
        val login: String,
        /** 初めに見せるタブ */
        val tab: ProfileTab = ProfileTab.Overview,
    ) : OfOwner

    @Serializable
    data class Project(
        val ref: ProjectRef,
        /** 初めに見せる view の番号。null なら、先頭の view を見せる */
        val view: Int? = null,
    ) : OfOwner

    @Serializable
    data class Package(
        val ref: PackageRef,
    ) : OfOwner

    /** 利用者か organization につながる人の一覧 */
    @Serializable
    data class People(
        val login: String,
        /** 初めに見せる集まり */
        val group: PeopleGroup,
    ) : OfOwner

    /** GitHub の全体か、1 つのリポジトリの中の検索 */
    @Serializable
    data class Search(
        /** 検索を開いたリポジトリ。null なら GitHub の全体だけを探す */
        override val repository: RepositoryRef? = null,
        /** 初めに見せる種類 */
        val kind: SearchKind = SearchKind.Pulls,
        /** 初めに探す言葉 */
        val words: String = "",
        /** 下に重なっている検索の画面の数。同じ言葉で開き直したときに、下の画面で書き替えた言葉を引き継がないように見分ける */
        val depth: Int = 0,
    ) : Route

    @Serializable
    data object Settings : Route

    /** アプリに入っているソフトウェアの、ライセンスの一覧 */
    @Serializable
    data object Licenses : Route
}

/** iOS では、NavKey を実装した型をリフレクションで探せないため、型を登録する */
@OptIn(ExperimentalSerializationApi::class)
internal val RouteConfiguration =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) { subclassesOfSealed<Route>() }
            }
    }
