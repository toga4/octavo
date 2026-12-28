package dev.clomie.octavo

import java.awt.GraphicsEnvironment
import kotlin.test.Test
import kotlin.test.assertTrue

class HeadlessTest {
    /** テストを動かすたびに、開発者が使っているアプリからフォーカスを奪わない */
    @Test
    fun runsWithoutWindows() = assertTrue(GraphicsEnvironment.isHeadless())
}
