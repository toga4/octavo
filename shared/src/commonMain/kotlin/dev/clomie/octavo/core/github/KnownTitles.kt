package dev.clomie.octavo.core.github

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** 題名を持ち、押すと 1 つの画面で開くもの */
interface Titled {
    /** GitHub の Web で見る場所 */
    val url: String
    val title: String
}

/**
 * 一覧や通知などで読んだ、PR・Issue・コミットなどの題名。
 *
 * 開いた画面で、読み終える前から題名を見せるために、ログインしていて、アプリが動いている間だけ覚えておく。
 */
class KnownTitles {
    private val titles = MutableStateFlow(emptyMap<String, String>())

    /** [url] で見られるものの題名。まだ読んでいなければ null */
    operator fun get(url: String): String? = titles.value[url.lowercase()]

    /** [items] の題名を覚える。多くなったら、先に読んだものから忘れる */
    fun remember(items: Iterable<Titled>) = add(items.associate { it.url.lowercase() to it.title })

    fun remember(
        url: String,
        title: String,
    ) = add(mapOf(url.lowercase() to title))

    fun clear() = titles.update { emptyMap() }

    private fun add(found: Map<String, String>) =
        titles.update { old ->
            // 読み直したものは、新しいものとして並べ直す
            val all = (old - found.keys) + found
            all.entries.drop((all.size - MAX_TITLES).coerceAtLeast(0)).associate { it.toPair() }
        }

    internal companion object {
        const val MAX_TITLES = 1000
    }
}
