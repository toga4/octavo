package dev.clomie.octavo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * アプリ全体を動かすテストで、GitHub に届いた問い合わせなどを残す記録。
 *
 * [FakePlatform] の GitHub は、テストとは別のスレッドで応答する。
 * 普通のリストに残すと、テストが読んでいる間に増えて、ときどき例外で落ちる。
 */
class Records<T> {
    private val state = MutableStateFlow(emptyList<T>())

    /** 今までに残したもの。後から増えても、変わらない */
    val all: List<T> get() = state.value

    operator fun plusAssign(item: T) = state.update { it + item }
}
