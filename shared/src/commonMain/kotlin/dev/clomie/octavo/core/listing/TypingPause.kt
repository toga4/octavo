package dev.clomie.octavo.core.listing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** 絞り込みの言葉を打っている間は、1 文字ごとに一覧を読まず、入力が止まるのを待つ */
class TypingPause(
    private val scope: CoroutineScope,
) {
    private var waiting: Job? = null

    /** 条件が変わったら呼ぶ。[isTyping] なら入力が止まってから、そうでなければすぐに [read] を呼ぶ。待っていた前の [read] は呼ばない */
    fun change(
        isTyping: Boolean,
        read: () -> Unit,
    ) {
        waiting?.cancel()
        if (!isTyping) return read()
        waiting =
            scope.launch {
                delay(PAUSE)
                read()
            }
    }

    private companion object {
        val PAUSE = 400.milliseconds
    }
}
