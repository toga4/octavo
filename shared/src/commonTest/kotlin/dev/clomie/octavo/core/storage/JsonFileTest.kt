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
import okio.FileMetadata
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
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
    fun keepsBrokenFileAfterUpdate() =
        runTest {
            fileSystem.createDirectories(directory)
            fileSystem.write(path) { writeUtf8("[1") }
            val file = newFile()
            file.load()

            file.update { it + "b" }

            assertEquals(listOf("a", "b"), newFile().apply { load() }.state.value)
            assertEquals(listOf("[1"), brokenContents())
        }

    @Test
    fun keepsEveryBrokenFile() =
        runTest {
            for (content in listOf("[1", "{}")) {
                fileSystem.createDirectories(directory)
                fileSystem.write(path) { writeUtf8(content) }
                val file = newFile()
                file.load()
                file.update { it + "b" }
            }

            assertEquals(listOf("[1", "{}"), brokenContents())
        }

    @Test
    fun usesDefaultWhenBrokenFileCannotBeRenamed() =
        runTest {
            fileSystem.createDirectories(directory)
            fileSystem.write(path) { writeUtf8("[1") }
            val unmovable =
                object : ForwardingFileSystem(fileSystem) {
                    override fun atomicMove(
                        source: Path,
                        target: Path,
                    ) = throw IOException("denied")
                }

            val file = JsonFile(unmovable, directory, "names.json", ListSerializer(String.serializer()), listOf("a"))
            file.load()

            assertEquals(listOf("a"), file.state.value)
        }

    @Test
    fun usesDefaultWhenFileCannotBeChecked() =
        runTest {
            val unreadable =
                object : ForwardingFileSystem(fileSystem) {
                    override fun metadataOrNull(path: Path): FileMetadata? = throw IOException("denied")
                }

            val file = JsonFile(unreadable, directory, "names.json", ListSerializer(String.serializer()), listOf("a"))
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

    /** 読めずに名前を変えて残したファイルの内容。残した順に並べる */
    private fun brokenContents() =
        fileSystem
            .list(directory)
            .filter { it != path }
            .sortedBy { it.name }
            .map { fileSystem.read(it) { readUtf8() } }

    private fun newFile(dispatcher: CoroutineDispatcher = Dispatchers.Default) =
        JsonFile(fileSystem, directory, "names.json", ListSerializer(String.serializer()), listOf("a"), dispatcher)
}
