package dev.clomie.octavo.core.storage

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

class JsonFileTest {
    private val fileSystem = FakeFileSystem()
    private val path = "/data/names.json".toPath()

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
            assertEquals(listOf(path), fileSystem.list(path.parent!!))
        }

    @Test
    fun usesDefaultWhenFileIsBroken() =
        runTest {
            fileSystem.createDirectories(path.parent!!)
            fileSystem.write(path) { writeUtf8("[1") }

            val file = newFile()
            file.load()

            assertEquals(listOf("a"), file.state.value)
        }

    private fun newFile() = JsonFile(fileSystem, path, ListSerializer(String.serializer()), listOf("a"))
}
