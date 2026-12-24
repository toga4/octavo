package dev.clomie.octavo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

/**
 * ViewModel の処理を、アプリと同じように 1 本のスレッドで動かす。
 *
 * `UnconfinedTestDispatcher` では、通信などを待った後の処理が別のスレッドで続き、テストと同時に進むことがある。
 * 頼んだ処理は、テストが何かを待つか、`runCurrent` を呼ぶと始まる。
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class ViewModelTest {
    @BeforeTest
    fun setUpMain() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDownMain() = Dispatchers.resetMain()
}
