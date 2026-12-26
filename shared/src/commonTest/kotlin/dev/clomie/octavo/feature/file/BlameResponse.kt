package dev.clomie.octavo.feature.file

/** blame の応答。[ranges] は、範囲の初めと終わりの行・コミットの名前・新しさ */
fun blameResponse(vararg ranges: BlameSample): String {
    val nodes =
        ranges.joinToString {
            """{"startingLine": ${it.first}, "endingLine": ${it.last}, "age": ${it.age},
              "commit": {"id": "C_${it.commit}", "oid": "${it.commit}"}}"""
        }
    return """{"data": {"repository": {"object": {"blame": {"ranges": [$nodes]}}}}}"""
}

class BlameSample(
    val first: Int,
    val last: Int,
    val commit: String,
    val age: Int = 1,
)

/** 見出しに見せるコミット。[parent] が null なら、初めのコミット */
fun blamedCommitNode(
    commit: String,
    parent: String? = "${commit}0",
    isInParent: Boolean = true,
): String {
    val file = if (isInParent) """{"oid": "b10b"}""" else null
    val parents = parent?.let { """{"oid": "$it", "file": $file}""" }.orEmpty()
    return """{"id": "C_$commit", "oid": "$commit", "messageHeadline": "$commit の題名",
      "committedDate": "2026-12-20T09:00:00Z", "author": {"name": "Hana"}, "parents": {"nodes": [$parents]}}"""
}
