package dev.clomie.octavo

import dev.clomie.octavo.core.storage.JsonFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.KSerializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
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
    private val clock = StandardTestDispatcher()
    protected val fileSystem = FakeFileSystem()

    @BeforeTest
    fun setUpMain() = Dispatchers.setMain(clock)

    @AfterTest
    fun tearDownMain() = Dispatchers.resetMain()

    /** 端末に保存するファイル。別のスレッドで保存すると、テストが終わった後に ViewModel の処理が続くことがある */
    protected fun <T> savedFile(
        serializer: KSerializer<T>,
        default: T,
    ) = JsonFile(fileSystem, "/data".toPath(), serializer.descriptor.serialName, serializer, default, clock)
}
