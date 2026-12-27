package dev.clomie.octavo.core.code

/** 画面に見せる行の番号。`26` か `61–63` の形にする */
fun lineText(
    first: Int,
    last: Int = first,
): String = if (first == last) "$first" else "$first–$last"

/** 画面に見せる、コードの場所。`DiffLine.kt:26` の形にする。[lines] が null なら、ファイルの名前だけにする */
fun placeText(
    path: String,
    lines: String?,
): String = listOfNotNull(path.substringAfterLast('/'), lines).joinToString(":")
