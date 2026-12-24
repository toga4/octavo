package dev.clomie.octavo.core.diff

/** タブを、4 文字ごとの位置までの空白に直す */
fun String.expandTabs(): String {
    if ('\t' !in this) return this
    return buildString {
        for (char in this@expandTabs) {
            if (char == '\t') repeat(TAB_WIDTH - length % TAB_WIDTH) { append(' ') } else append(char)
        }
    }
}

private const val TAB_WIDTH = 4
