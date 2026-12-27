package dev.clomie.octavo.core.relation

private const val REPOSITORY = """"repository": {"name": "octavo", "owner": {"login": "toga4"}}"""

/** GitHub が返す、別の Issue */
internal fun relatedNode(
    id: String,
    number: Int,
    title: String,
): String = """{"id": "$id", "number": $number, "title": "$title", "state": "OPEN", $REPOSITORY}"""

/** GitHub が返す、別の PR */
internal fun relatedPullNode(
    id: String,
    number: Int,
    title: String,
    isDraft: Boolean = false,
): String = """{"id": "$id", "number": $number, "title": "$title", "state": "OPEN", "isDraft": $isDraft, $REPOSITORY}"""
