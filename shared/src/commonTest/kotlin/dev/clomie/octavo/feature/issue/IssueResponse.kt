package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.relation.relatedNode
import dev.clomie.octavo.core.relation.relatedPullNode
import dev.clomie.octavo.nodes

/** Issue の応答。担当者・ラベル・親・PR・sub-issue が 1 つずつある */
internal fun issueResponse(
    title: String = "一覧を足す",
    state: String = "OPEN",
    stateReason: String? = null,
    canUpdate: Boolean = true,
    canClose: Boolean = canUpdate,
    bodyHtml: String = "本文の文章",
    assignees: String = nodes("""{"__typename": "User", "id": "ren-id", "login": "ren-m"}"""),
    labels: String = nodes("""{"id": "label-1", "name": "enhancement", "color": "a2eeef"}"""),
    duplicateOf: String? = null,
): String =
    """
    {"data": {"repository": {"viewerPermission": "WRITE", "issue": {
      "id": "issue", "number": 12, "title": "$title", "state": "$state",
      "stateReason": ${stateReason?.let { "\"$it\"" }},
      $REPOSITORY,
      "bodyHTML": "${bodyHtml.replace("\"", "\\\"")}", "createdAt": "2026-01-01T00:00:00Z",
      "viewerCanUpdate": $canUpdate, "viewerCanClose": $canClose, "viewerCanReopen": $canClose, "viewerCanReact": true,
      "viewerCanAssign": $canUpdate, "viewerCanLabel": $canUpdate, "viewerCanSetMilestone": $canUpdate, "viewerCanType": $canUpdate,
      "milestone": {"id": "milestone-1", "title": "v1.0", "dueOn": "2026-02-01T00:00:00Z"},
      "issueType": {"id": "type-1", "name": "Feature", "color": "BLUE", "description": null},
      "author": {"__typename": "User", "login": "hana-k"},
      "assignedActors": $assignees,
      "labels": $labels,
      "parent": ${relatedNode("parent", number = 7, title = "移行する")},
      "duplicateOf": $duplicateOf,
      "subIssues": ${nodes(
        """{"id": "child", "number": 13, "title": "1 件を開く", "state": "CLOSED", "stateReason": "COMPLETED", $REPOSITORY}""",
    )},
      "closedByPullRequestsReferences": ${nodes(
        relatedPullNode("pull", number = 42, title = "一覧の行を直す", isDraft = true),
        relatedPullNode("typed", number = 43, title = "本文に書いてつないだ PR"),
    )},
      "manuallyLinkedPulls": ${nodes("""{"id": "pull"}""")},
      "viewerCanUpdateMetadata": $canUpdate,
      "viewerCanDelete": $canUpdate, "viewerCanSubscribe": true, "viewerSubscription": "UNSUBSCRIBED", "locked": true, "activeLockReason": "TOO_HEATED",
      "isPinned": true,
      "blockedBy": ${nodes(relatedNode("blocker", number = 8, title = "先に閉じる"))},
      "blocking": ${nodes()}
    }}}}
    """

private const val REPOSITORY = """"repository": {"name": "octavo", "owner": {"login": "toga4"}}"""

/** 細かい状態の応答。[own] は Issue の状態の名前で、null なら GitHub が状態を付けていない */
internal fun statusResponse(
    own: String? = "In progress",
    canSetStatus: Boolean = true,
): String =
    """
    {"data": {"repository": {
      "planningStatuses": ${nodes(*Statuses.values.toTypedArray())},
      "issue": {
        "id": "issue", "viewerCanSetStatus": $canSetStatus, "status": ${own?.let(Statuses::getValue)},
        "parent": {"id": "parent", "status": ${Statuses.getValue("Todo")}},
        "duplicateOf": {"id": "original", "status": ${Statuses.getValue("In review")}},
        "blockedBy": ${nodes("""{"id": "blocker", "status": ${Statuses.getValue("In progress")}}""")},
        "subIssues": ${nodes("""{"id": "child", "status": ${Statuses.getValue("Done")}}""")}
      }
    }}}
    """

private val Statuses: Map<String, String> =
    listOf(
        Triple("Draft", "backlog", "OPEN"),
        Triple("Backlog", "backlog", "OPEN"),
        Triple("Todo", "planned", "OPEN"),
        Triple("In progress", "started", "OPEN"),
        Triple("In review", "started", "OPEN"),
        Triple("Done", "completed", "CLOSED"),
        Triple("Not planned", "not_planned", "CLOSED"),
        Triple("Duplicate", "duplicate", "CLOSED"),
    ).associate { (name, key, state) ->
        name to """{"id": "$name", "name": "$name", "category": {"key": "$key", "state": "$state"}}"""
    }
