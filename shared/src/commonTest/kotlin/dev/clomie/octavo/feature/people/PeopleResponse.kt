package dev.clomie.octavo.feature.people

/** 人の一覧の応答 */
fun peopleResponse(
    vararg people: String,
    next: String? = null,
) = """{"data": {"owner": {"people": {"pageInfo": {"hasNextPage": ${next != null}, "endCursor": "$next"},
    "nodes": [${people.joinToString()}]}}}}"""
