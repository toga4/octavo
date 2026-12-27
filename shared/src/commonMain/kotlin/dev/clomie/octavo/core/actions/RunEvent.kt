package dev.clomie.octavo.core.actions

/** ワークフローを始めたできごとのうち、絞り込みで選べるもの */
enum class RunEvent(
    /** GitHub での名前 */
    internal val key: String,
    internal val label: String = key,
) {
    Push("push"),
    PullRequest("pull_request"),
    Schedule("schedule", "Scheduled"),
    Manual("workflow_dispatch", "Manual"),
    Release("release"),
    MergeGroup("merge_group"),
    PullRequestTarget("pull_request_target"),
    WorkflowRun("workflow_run"),
    RepositoryDispatch("repository_dispatch"),
    Issues("issues"),
    IssueComment("issue_comment"),
    ;

    companion object {
        /** 一覧の行に出す言葉。push と PR は、ブランチの名前から分かるため出さない */
        fun wordOf(key: String): String? =
            when (key) {
                Push.key, PullRequest.key -> null
                else -> entries.firstOrNull { it.key == key }?.label ?: key
            }
    }
}
