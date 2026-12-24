package dev.clomie.octavo.core.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path

/** 小さなデータを、[directory] の 1 つの JSON のファイルに保存する */
class JsonFile<T>(
    private val fileSystem: FileSystem,
    private val directory: Path,
    private val name: String,
    private val serializer: KSerializer<T>,
    private val default: T,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val path = directory / name

    /** 書いている途中でアプリが終わっても、前の内容が残るように、書き終えてから [path] に置き換える */
    private val temporary = directory / "$name.tmp"
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(default)
    val state: StateFlow<T> = mutableState.asStateFlow()

    /**
     * 保存した値を読む。ファイルが無ければ、既定の値にする。
     *
     * 読めないファイルがあれば、次の [update] で上書きして内容を失わないように、名前を変えて残してから既定の値にする。
     */
    suspend fun load() {
        mutex.withLock {
            mutableState.value = withContext(dispatcher) { read() ?: default }
        }
    }

    private fun read(): T? {
        if (!fileSystem.exists(path)) return null
        return try {
            format.decodeFromString(serializer, fileSystem.read(path) { readUtf8() })
        } catch (_: IOException) {
            setAside()
            null
        } catch (_: IllegalArgumentException) {
            setAside()
            null
        }
    }

    /** 読めなかったファイルを、同じディレクトリの、まだ無い名前へ移す。移せなくても、アプリは続ける */
    private fun setAside() {
        val destination =
            generateSequence(1) { it + 1 }.map { directory / "$name.broken-$it" }.first { !fileSystem.exists(it) }
        try {
            fileSystem.atomicMove(path, destination)
        } catch (_: IOException) {
            // 移せなければ、読めなかったファイルは次の保存で上書きされる
        }
    }

    /**
     * 保存できなければ、値を変えずに [IOException] を投げる。
     *
     * 途中で取り消されても最後まで進め、保存した値と [state] をそろえる。
     */
    suspend fun update(transform: (T) -> T) =
        withContext(NonCancellable) {
            mutex.withLock {
                val value = transform(mutableState.value)
                withContext(dispatcher) {
                    fileSystem.createDirectories(directory)
                    fileSystem.write(temporary) { writeUtf8(format.encodeToString(serializer, value)) }
                    fileSystem.atomicMove(temporary, path)
                }
                mutableState.value = value
            }
        }

    private companion object {
        val format = Json { ignoreUnknownKeys = true }
    }
}
