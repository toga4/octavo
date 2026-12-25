package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.resources.Res
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 図を描くページ。
 *
 * 図の文は、PR を書いただれかの入力である。ページには、アプリに入れたファイルだけを読ませ、通信をさせない。
 */
object DiagramPage {
    /** 実在しないホスト。ファイルを渡し損ねても、外のサーバーにつながらない */
    const val ORIGIN = "https://diagram.invalid"
    const val URL = "$ORIGIN/index.html"

    private val files =
        mapOf(
            "index.html" to File("files/diagram/index.html", "text/html"),
            "diagram.js" to File("files/diagram/diagram.js", "text/javascript"),
            "mermaid.min.js" to File("files/diagram/mermaid.min.js", "text/javascript"),
            "regular.ttf" to File("font/ibm_plex_sans_jp_regular.ttf", "font/ttf"),
            "semibold.ttf" to File("font/ibm_plex_sans_jp_semibold.ttf", "font/ttf"),
        )

    /** ページが読むファイル。[url] がページのファイルでなければ null */
    fun fileOf(url: String): File? = if (url.startsWith("$ORIGIN/")) files[url.removePrefix("$ORIGIN/")] else null

    class File internal constructor(
        private val path: String,
        val contentType: String,
    ) {
        suspend fun read(): ByteArray = Res.readBytes(path)
    }
}

/** ページに 1 回だけ送る、図の文と配色 */
@Serializable
data class DiagramRequest(
    val source: String,
    val theme: Map<String, String>,
) {
    fun toMessage(): String = Json.encodeToString(this)
}

/** ページが返す結果 */
sealed interface DiagramResult {
    data class Drawn(
        val width: Int,
        val height: Int,
    ) : DiagramResult

    /** 図の書き方に誤りがあるか、描く部品が止まった */
    data object Failed : DiagramResult

    companion object {
        /** ページから受け取った [message] を読む。ページは、信用できない文を扱うため、数だけを決まった範囲で受け取る */
        fun of(message: String?): DiagramResult {
            val (width, height) = Size.matchEntire(message.orEmpty())?.destructured ?: return Failed
            return Drawn(width.toInt(), height.toInt())
        }

        private val Size = Regex("""([1-9]\d{0,4}) ([1-9]\d{0,4})""")
    }
}
