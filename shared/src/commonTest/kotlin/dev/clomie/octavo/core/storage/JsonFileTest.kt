package dev.clomie.octavo.core.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import okio.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class JsonFileTest {
    private val fileSystem = FakeFileSystem()
    private val directory = "/data".toPath()
    private val path = directory / "names.json"

    @Test
    fun keepsValueAfterRestart() =
        runTest {
            val file = newFile()
            file.load()
            file.update { it + "b" }

            val reopened = newFile()
            reopened.load()

            assertEquals(listOf("a", "b"), file.state.value)
            assertEquals(listOf("a", "b"), reopened.state.value)
            assertEquals(listOf(path), fileSystem.list(directory))
        }

    @Test
    fun usesDefaultWhenFileIsBroken() =
        runTest {
            fileSystem.createDirectories(directory)
            fileSystem.write(path) { writeUtf8("[1") }

            val file = newFile()
            file.load()

            assertEquals(listOf("a"), file.state.value)
        }

    @Test
    fun keepsPreviousValueWhenWritingFails() =
        runTest {
            val file = newFile()
            // ディレクトリを作る場所に、ファイルがある
            fileSystem.write(directory) {}

            assertFailsWith<IOException> { file.update { it + "b" } }

            assertEquals(listOf("a"), file.state.value)
        }

    @Test
    fun savesEvenIfCallerIsCancelled() =
        runTest {
            val file = newFile(StandardTestDispatcher(testScheduler))
            val saving = launch(UnconfinedTestDispatcher(testScheduler)) { file.update { it + "b" } }

            saving.cancelAndJoin()

            val reopened = newFile()
            reopened.load()
            assertEquals(listOf("a", "b"), file.state.value)
            assertEquals(listOf("a", "b"), reopened.state.value)
        }

    private fun newFile(dispatcher: CoroutineDispatcher = Dispatchers.Default) =
        JsonFile(fileSystem, directory, "names.json", ListSerializer(String.serializer()), listOf("a"), dispatcher)
}
