package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.nodes

/** 概要の問い合わせへの応答 */
internal fun pullResponse(
    state: String = "OPEN",
    isDraft: Boolean = false,
    reviewDecision: String? = null,
    checks: String = nodes(),
    /** [checks] のほかに、ワークフローの実行ごとにある、チェックのまとまり */
    suites: String = nodes(),
    labels: String? = null,
    closingIssues: String = nodes(),
    manuallyLinkedIssues: String = nodes(),
    requests: String = nodes(),
    error: String? = null,
    errorField: String? = null,
    bodyHtml: String = "本文の文章",
    head: String = "head",
    base: String = "main",
    merge: MergeAnswer = MergeAnswer(),
    /** 自分が書き始めて、まだ送っていないレビューの数 */
    pendingReviews: Int = 0,
    stack: String = "null",
    /** stack の中の位置 */
    position: Int = 0,
): String {
    val path = errorField?.let { """, "path": ["repository", "pullRequest", "$it"]""" }.orEmpty()
    val errors = error?.let { """, "errors": [{"message": "$it"$path}]""" }.orEmpty()
    return """
        {"data": {"repository": {
          "viewerPermission": ${merge.permission.quoted()}, "viewerDefaultMergeMethod": "${merge.preferredMethod}",
          "mergeCommitAllowed": ${"MERGE" in merge.methods}, "squashMergeAllowed": ${"SQUASH" in merge.methods},
          "rebaseMergeAllowed": ${"REBASE" in merge.methods}, "autoMergeAllowed": ${merge.allowsAutoMerge},
          "pullRequest": {
          "mergeStateStatus": "${merge.state}", "isInMergeQueue": ${merge.isInQueue},
          "isMergeQueueEnabled": ${merge.usesQueue},
          "viewerCanEnableAutoMerge": ${merge.canChangeAutoMerge && merge.autoMergeMethod == null},
          "viewerCanDisableAutoMerge": ${merge.canChangeAutoMerge && merge.autoMergeMethod != null},
          "autoMergeRequest": ${merge.autoMergeMethod?.let { """{"mergeMethod": "$it"}""" }},
          "stackAutoMergeRequest": ${(merge.stackAutoMergeMethod ?: merge.autoMergeMethod)?.let {
        """{"mergeMethod": "$it"}"""
    }},
          "stackEntry": ${"""{"position": $position}""".takeIf { stack != "null" }}, "stack": $stack,
          "viewerCanMergeAsAdmin": ${merge.canMergeAsAdmin}, "approvals": ${nodes(*merge.approvals())},
          "baseRef": {"rules": ${nodes(*merge.rules.toTypedArray())}, "branchProtectionRule": ${merge.protection},
            "refUpdateRule": ${merge.updateRule}},
          "id": "pull-1", "title": "差分を読みやすくする", "bodyHTML": "${bodyHtml.replace("\"", "\\\"")}", "state": "$state", "isDraft": $isDraft,
          "createdAt": "2026-01-02T03:04:05Z", "additions": 1, "deletions": 2, "changedFiles": 3,
          "headRef": ${merge.headRef}, "headRepository": {"id": "head-repository", "viewerPermission": ${merge.permission.quoted()}},
          "viewerCanUpdateBranch": true, "viewerCanDeleteHeadRef": true,
          "headRefName": "line-display", "headRefOid": "$head", "baseRefName": "$base",
          "viewerCanUpdate": true, "viewerCanAssign": true, "viewerCanLabel": true, "assignedActors": ${nodes()}, "milestone": null,
          "closingIssuesReferences": $closingIssues, "manuallyLinkedIssues": $manuallyLinkedIssues, "viewerCanReact": true, "viewerDidAuthor": true,
          "viewerCanSubscribe": true, "viewerSubscription": "SUBSCRIBED", "locked": false, "activeLockReason": null,
          "reviewDecision": ${reviewDecision.quoted()},
          "reviewRequests": $requests, "latestOpinionatedReviews": null, "pendingReviews": {"totalCount": $pendingReviews}, "labels": $labels, "reviewThreads": ${nodes(
        *merge.threads(),
    )}, "commits": {"totalCount": 3},
          "lastCommit": {"nodes": [{"commit": {"checkSuites": $suites, "statusCheckRollup": {"contexts": $checks}}}]}
        }}}$errors}
    """
}

/** stack に並ぶ PR。[state] は `mergeStateStatus` である */
internal fun stackEntry(
    position: Int,
    state: String = "CLEAN",
    isDraft: Boolean = false,
    isMerged: Boolean = false,
) = """{"position": $position, "merging": {"mergeStateStatus": "$state"}, "pullRequest": {
    "id": "stacked-$position", "number": ${40 + position}, "title": "$position 番目", "isDraft": $isDraft,
    "state": "${if (isMerged) "MERGED" else "OPEN"}",
    "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}}}}"""

internal fun stack(vararg entries: String) = """{"baseRefName": "main", "entries": ${nodes(*entries)}}"""

/** 概要の問い合わせへの応答のうち、マージできるかにかかわる項目 */
internal class MergeAnswer(
    val state: String = "CLEAN",
    val permission: String? = "ADMIN",
    val methods: Set<String> = setOf("MERGE"),
    val preferredMethod: String = "MERGE",
    val isInQueue: Boolean = false,
    val usesQueue: Boolean = false,
    val canMergeAsAdmin: Boolean = false,
    val allowsAutoMerge: Boolean = false,
    val canChangeAutoMerge: Boolean = allowsAutoMerge,
    /** 予約したときの方法。null なら、予約していない */
    val autoMergeMethod: String? = null,
    /** stack の上にある PR から予約したときの方法 */
    val stackAutoMergeMethod: String? = null,
    private val approvalCount: Int = 0,
    private val unresolvedCount: Int = 0,
    val rules: List<String> = emptyList(),
    val protection: String? = null,
    val updateRule: String? = null,
    /** 先端のブランチ。消していれば null */
    val headRef: String? = """{"id": "head-ref"}""",
) {
    fun approvals() = Array(approvalCount) { """{"state": "APPROVED"}""" }

    fun threads() = Array(unresolvedCount) { """{"isResolved": false}""" }
}

/** ルールセットのルール 1 つ。ルールセットの名前は、番号から決める */
internal fun rule(
    type: String,
    ruleset: Int = 1,
    parameters: String? = "{}",
) =
    """{"type": "$type", "parameters": $parameters, "repositoryRuleset": {"databaseId": $ruleset, "name": "ruleset $ruleset"}}"""

internal fun reviewRule(
    approvals: Int,
    ruleset: Int = 1,
    requiresResolution: Boolean = false,
    methods: String = """"MERGE", "SQUASH", "REBASE"""",
) = rule(
    "PULL_REQUEST",
    ruleset,
    """{"requiredApprovingReviewCount": $approvals, "requireCodeOwnerReview": false, "requireLastPushApproval": false,
    "requiredReviewers": [], "requiredReviewThreadResolution": $requiresResolution, "allowedMergeMethods": [$methods]}""",
)

internal fun checkRule(
    vararg contexts: String,
    ruleset: Int = 1,
    isStrict: Boolean = false,
) = rule(
    "REQUIRED_STATUS_CHECKS",
    ruleset,
    """{"strictRequiredStatusChecksPolicy": $isStrict,
    "requiredStatusChecks": [${contexts.joinToString { """{"context": "$it"}""" }}]}""",
)

internal fun checkRun(
    name: String,
    conclusion: String?,
    isRequired: Boolean = false,
) = """{"__typename":"CheckRun","name":"$name","status":"${if (conclusion == null) "IN_PROGRESS" else "COMPLETED"}",
    "conclusion":${conclusion.quoted()},"startedAt":"2026-01-01T00:00:00Z","isRequired":$isRequired}"""

private fun String?.quoted() = this?.let { "\"$it\"" }
