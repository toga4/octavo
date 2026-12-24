package dev.clomie.octavo.core.github

/** 流れてくるバイト列の、後ろの [capacity] バイトだけを残す */
internal class TailBuffer(
    private val capacity: Int,
) {
    private val buffer = ByteArray(capacity)
    private var written = 0L

    /** 先頭を捨てたかどうか */
    val isCut: Boolean get() = written > capacity

    /** [bytes] の先頭から [count] バイトを加える */
    fun append(
        bytes: ByteArray,
        count: Int,
    ) {
        // 後ろの [capacity] バイトだけが残るため、それより前は読み飛ばす
        val skipped = maxOf(0, count - capacity)
        for (index in skipped until count) buffer[((written + index) % capacity).toInt()] = bytes[index]
        written += count
    }

    fun toByteArray(): ByteArray {
        if (written <= capacity) return buffer.copyOf(written.toInt())
        val start = (written % capacity).toInt()
        return buffer.copyOfRange(start, capacity) + buffer.copyOfRange(0, start)
    }
}
