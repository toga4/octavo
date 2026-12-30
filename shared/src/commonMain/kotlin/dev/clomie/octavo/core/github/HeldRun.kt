package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/**
 * 人の承認を待っている、GitHub Actions のワークフローの実行。
 *
 * 初めて PR を送ってきた人の fork からの PR などで、GitHub が実行を止める。
 * ジョブをまだ作っていないため、チェックの一覧 (`statusCheckRollup`) には出ない。
 */
data class HeldRun(
    val id: Long,
    val workflow: String,
) {
    @Serializable
    class SuiteNode(
        internal val conclusion: String? = null,
        internal val workflowRun: CheckNode.WorkflowRun? = null,
    )

    companion object {
        /** GraphQL の `Commit` の項目。ほかのアプリは push ごとに空のまとまりを作るため、GitHub Actions の番号で絞る */
        const val FIELDS =
            "checkSuites(first: 100, filterBy: { appId: 15368 }) { ${Nodes.PAGE_INFO} " +
                "nodes { conclusion workflowRun { databaseId workflow { name } } } }"

        /**
         * [permission] の利用者が、PR の実行を承認できる。
         *
         * bot が作った PR の実行も承認を待つことがあるが、GitHub の API は、fork からの PR の実行しか受け付けない。
         */
        fun canApprove(
            permission: String?,
            isFromFork: Boolean,
            isOpen: Boolean,
        ): Boolean = isFromFork && isOpen && permission in WRITERS

        /** 1 つのコミットの実行が 100 を超えることは、ほとんど無いため、続きは読まない */
        internal fun of(suites: Nodes<SuiteNode>?): List<HeldRun> =
            suites?.firstPage().orEmpty().filter { it.conclusion == "ACTION_REQUIRED" }.mapNotNull { suite ->
                suite.workflowRun?.run { databaseId?.let { HeldRun(it, workflow?.name.orEmpty()) } }
            }
    }
}
