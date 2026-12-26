package dev.clomie.octavo.feature.file

/** コード検索の応答。[paths] のファイルが見つかった */
fun usageSearchResponse(vararg paths: String): String =
    """{"total_count": ${paths.size}, "items": [${paths.joinToString { """{"path": "$it"}""" }}]}"""

/** ファイルの中身の応答。[texts] は、JSON の文字列か、ファイルが無いことを示す null */
fun usageFilesResponse(vararg texts: String): String {
    val files =
        texts.withIndex().joinToString { (index, text) ->
            """"file$index": ${if (text == "null") null else """{"text": $text}"""}"""
        }
    return """{"data": {"repository": {$files}}}"""
}
