package dev.clomie.octavo.core.issue

import kotlinx.serialization.Serializable

/** Issue の状態 */
data class IssueStatus(
    /** GitHub が付けた ID。[Basic] の状態では null */
    val id: String?,
    val name: String,
    val stage: Stage,
) {
    val isClosed: Boolean get() = stage in setOf(Stage.Completed, Stage.Dropped, Stage.Duplicate)

    /** 選ぶには、元の Issue を指定する必要がある */
    val isDuplicate: Boolean get() = stage == Stage.Duplicate

    /** 作業の進み具合。状態の名前は持ち主が変えられるため、アイコンと色はこの値で選ぶ */
    enum class Stage { Draft, Backlog, Planned, Started, Finishing, Completed, Dropped, Duplicate }

    companion object {
        private val Open = IssueStatus(id = null, "Open", Stage.Backlog)
        private val Completed = IssueStatus(id = null, "Completed", Stage.Completed)
        private val NotPlanned = IssueStatus(id = null, "Not planned", Stage.Dropped)
        private val Duplicate = IssueStatus(id = null, "Duplicate", Stage.Duplicate)

        /** 細かい状態を読めないか選べないときに使う、開いているか閉じているかだけの状態 */
        val Basic: List<IssueStatus> = listOf(Open, Completed, NotPlanned, Duplicate)

        /** GraphQL の `state` と `stateReason` が表す状態 */
        fun of(
            state: String,
            reason: String?,
        ): IssueStatus =
            when {
                state == "OPEN" -> Open
                reason == "NOT_PLANNED" -> NotPlanned
                reason == "DUPLICATE" -> Duplicate
                else -> Completed
            }
    }
}

/**
 * GraphQL の PlanningStatus。問い合わせには [FIELDS] を使う。
 *
 * GitHub の public preview なので、項目が変わることがある。変わると問い合わせ全体が失敗するため、ほかの項目と一緒に読まない。
 */
@Serializable
class IssueStatusNode(
    private val id: String,
    private val name: String,
    private val category: Category,
) {
    private val isStarted: Boolean get() = category.key == "started"

    /** [all] は、同じ持ち主が使うすべての状態を、GitHub が見せる順に並べたもの */
    fun toStatus(all: List<IssueStatusNode>): IssueStatus {
        val stage =
            when {
                category.key == "completed" -> IssueStatus.Stage.Completed

                category.key == "duplicate" -> IssueStatus.Stage.Duplicate

                category.state == "CLOSED" -> IssueStatus.Stage.Dropped

                category.key == "planned" -> IssueStatus.Stage.Planned

                // GitHub は、In progress と In review を同じ分類にしている。2 つ目からは、終わりに近いとみなす
                isStarted && all.filter { it.isStarted }.indexOfFirst { it.id == id } > 0 -> IssueStatus.Stage.Finishing

                isStarted -> IssueStatus.Stage.Started

                // Draft は Backlog と同じ分類で、名前でしか見分けられない
                name == "Draft" -> IssueStatus.Stage.Draft

                else -> IssueStatus.Stage.Backlog
            }
        return IssueStatus(id, name, stage)
    }

    @Serializable
    class Category(
        val key: String,
        val state: String,
    )

    companion object {
        const val FIELDS = "id name category { key state }"
    }
}
