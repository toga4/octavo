package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.clomie.octavo.core.diff.FileKind

/** ファイルツリーの、見ている位置と、隠しているもの */
@Stable
internal class FileTreeState(
    val lazy: LazyListState,
    hiddenKinds: MutableState<Set<FileKind>>,
    closedDirectories: MutableState<Set<String>>,
) {
    var hiddenKinds by hiddenKinds
        private set
    private var closedDirectories by closedDirectories

    fun toggle(kind: FileKind) {
        hiddenKinds = hiddenKinds.toggle(kind)
    }

    fun toggle(directory: FileTreeRow.Directory) {
        closedDirectories = closedDirectories.toggle(directory.path)
    }

    fun rowsOf(files: List<DiffFileState>): List<FileTreeRow> {
        val shown = files.filter { it.file.kind !in hiddenKinds }
        // 種類が 1 つだけなら切り替えるボタンを出さないため、隠さない
        val hasOneKind = files.distinctBy { it.file.kind }.size == 1
        return (if (hasOneKind) files else shown).toTreeRows(closedDirectories)
    }

    private fun <T> Set<T>.toggle(item: T) = if (item in this) this - item else this + item
}

@Composable
internal fun rememberFileTreeState(): FileTreeState {
    val lazy = rememberLazyListState()
    val hiddenKinds = rememberSaveable { mutableStateOf(setOf(FileKind.Generated)) }
    val closedDirectories = rememberSaveable { mutableStateOf(emptySet<String>()) }
    return remember(lazy, hiddenKinds, closedDirectories) { FileTreeState(lazy, hiddenKinds, closedDirectories) }
}
