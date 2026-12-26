package dev.clomie.octavo.core.github

import io.ktor.http.URLDecodeException
import io.ktor.http.decodeURLQueryComponent

/**
 * URL の一部を、`%` で表した文字を戻して読む。途中で切れた URL のように、`%` の後ろが壊れていたら null を返す。
 *
 * [plusIsSpace] は、`?` の後ろを読むときに true にする。
 */
internal fun String.decodeUrl(plusIsSpace: Boolean = false): String? =
    try {
        decodeURLQueryComponent(plusIsSpace = plusIsSpace)
    } catch (_: URLDecodeException) {
        null
    }
