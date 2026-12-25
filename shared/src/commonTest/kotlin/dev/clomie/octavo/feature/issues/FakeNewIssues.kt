package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.nodes

internal val OCTAVO = RepositoryRef("toga4", "octavo")
internal val WEB = RepositoryRef("nagi", "web")
internal val BUG = IssueTemplate("不具合", "[不具合] ", "## 起きたこと\n")
internal val WISH = IssueTemplate("要望", body = "## ほしい動き\n")

/** Issue を作る画面の問い合わせへの応答。[templates] は、リポジトリごとの雛形 */
internal fun newIssueResponse(
    body: String,
    templates: Map<RepositoryRef, List<IssueTemplate>> = mapOf(OCTAVO to listOf(BUG, WISH)),
    allowsBlank: Boolean = true,
): String =
    when {
        "createIssue" in body -> {
            """{"data": {"result": {"issue": {"number": 12}}}}"""
        }

        "viewer" in body && "repositories(" in body -> {
            val repositories =
                listOf(OCTAVO, WEB).map {
                    """{"name": "${it.name}", "owner": {"__typename": "User", "login": "${it.owner}"}}"""
                }
            """{"data": {"viewer": {"repositories": ${nodes(*repositories.toTypedArray())}}}}"""
        }

        else -> {
            val repository = listOf(OCTAVO, WEB).first { """"repo":"${it.name}"""" in body }
            val found =
                templates[repository].orEmpty().joinToString {
                    """{"name": "${it.name}", "title": "${it.title}", "body": "${it.body.replace("\n", "\\r\\n")}"}"""
                }
            """{"data": {"repository": {"id": "id-of-${repository.name}", "isBlankIssuesEnabled": $allowsBlank,
                "issueTemplates": [$found]}}}"""
        }
    }
