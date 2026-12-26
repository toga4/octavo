package dev.clomie.octavo.feature.recheck

/** 行の範囲と、それを変えたコミットの組。後の組ほど新しいコミットにする */
internal fun blameResponse(vararg ranges: Pair<IntRange, String>): String {
    val nodes =
        ranges.withIndex().joinToString { (index, range) ->
            """{"startingLine": ${range.first.first}, "endingLine": ${range.first.last},
                "commit": {"oid": "${range.second}", "committedDate": "2026-01-0${index + 1}T00:00:00Z"}}"""
        }
    return """{"data": {"repository": {"object": {"blame": {"ranges": [$nodes]}}}}}"""
}
