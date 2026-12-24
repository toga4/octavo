package dev.clomie.octavo.core.storage

import kotlinx.coroutines.Dispatchers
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

/** 小さなデータを 1 つの JSON のファイルに保存する */
class JsonFile<T>(
    private val fileSystem: FileSystem,
    private val path: Path,
    private val serializer: KSerializer<T>,
    private val default: T,
) {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(default)
    val state: StateFlow<T> = mutableState.asStateFlow()

    /** 保存した値を読む。ファイルが無いか壊れていれば、既定の値にする */
    suspend fun load() {
        mutex.withLock {
            mutableState.value =
                withContext(Dispatchers.Default) {
                    try {
                        format.decodeFromString(serializer, fileSystem.read(path) { readUtf8() })
                    } catch (_: IOException) {
                        default
                    } catch (_: IllegalArgumentException) {
                        default
                    }
                }
        }
    }

    suspend fun update(transform: (T) -> T) {
        mutex.withLock {
            val value = transform(mutableState.value)
            mutableState.value = value
            withContext(Dispatchers.Default) {
                // 書いている途中でアプリが終わっても、前の内容が残るようにする
                val temporary = path.parent!! / "${path.name}.tmp"
                fileSystem.createDirectories(path.parent!!)
                fileSystem.write(temporary) { writeUtf8(format.encodeToString(serializer, value)) }
                fileSystem.atomicMove(temporary, path)
            }
        }
    }

    private companion object {
        val format = Json { ignoreUnknownKeys = true }
    }
}
