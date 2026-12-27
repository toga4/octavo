package dev.clomie.octavo.core.text

/** 数と、英語の名前。1 つなら単数形にする */
fun countText(
    count: Int,
    noun: String,
): String = if (count == 1) "1 $noun" else "$count ${noun}s"
