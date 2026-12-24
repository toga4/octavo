package dev.clomie.octavo

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf

/** GitHub が転送する、ログを置くホスト */
const val BLOB_HOST = "blob.example.net"

/** 署名つきの転送先。Azure の署名と同じように、`/`・`+`・`=`・`:` を % で書く。この文字列は、ログにも失敗の文にも出てはならない */
const val BLOB_SIGNATURE = "sig=SECRET%2Fa%2Bb%3D&se=2026-12-24T19%3A20%3A00Z&sv=2023-11-03"

const val BLOB_URL = "https://$BLOB_HOST/logs/1?$BLOB_SIGNATURE"

/** GitHub の API が、ログを置くホストへ転送する応答 */
fun MockRequestHandleScope.redirectToBlob(): HttpResponseData =
    respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, BLOB_URL))

/** [file] を返す。[supportsRange] なら、`bytes=from-to` と `bytes=from-` の範囲の指定に応じる */
fun MockRequestHandleScope.serveFile(
    request: HttpRequestData,
    file: ByteArray,
    supportsRange: Boolean = true,
): HttpResponseData {
    val range = request.headers[HttpHeaders.Range]?.removePrefix("bytes=")
    if (range == null || !supportsRange) return respond(file, HttpStatusCode.OK)
    val (from, to) = range.split('-')
    val end = if (to.isEmpty()) file.size - 1 else to.toInt()
    return respond(
        file.copyOfRange(from.toInt(), end + 1),
        HttpStatusCode.PartialContent,
        headersOf(HttpHeaders.ContentRange, "bytes $from-$end/${file.size}"),
    )
}
