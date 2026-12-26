package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook

/** 参照した Issue か PR の、題名と状態 */
class ReferencedItem(
    val title: String,
    /** 状態を示すアイコンと色 */
    val look: (OctavoColors) -> StateLook,
)

/** 参照した Issue と PR を読む。読めなかったものは、結果に含めない */
fun interface ReferenceReader {
    suspend fun read(references: Set<MarkdownReference>): Map<MarkdownReference, ReferencedItem>
}

/**
 * 参照した Issue と PR の題名と状態。
 *
 * 画面をまたいで覚え、次に開いた画面では、読み直すまでの間も前の内容を見せる。
 */
@Stable
class ReferenceStore(
    private val reader: ReferenceReader,
) {
    private val items = mutableStateMapOf<MarkdownReference, ReferencedItem>()

    /** まだ読んでいないか、読めなければ null */
    operator fun get(reference: MarkdownReference): ReferencedItem? = items[reference]

    suspend fun load(references: Set<MarkdownReference>) = items.putAll(reader.read(references))
}

/** 画面を開いている間に、どの参照を読んだかの記録。[store] が無ければ、どの参照も元の文のまま見せる */
@Stable
internal class ReferenceRecords(
    private val store: ReferenceStore?,
) {
    private val loaded = mutableStateSetOf<MarkdownReference>()

    operator fun get(reference: MarkdownReference): ReferencedItem? = store?.get(reference)

    fun isLoaded(references: Set<MarkdownReference>): Boolean = store == null || loaded.containsAll(references)

    suspend fun load(references: Set<MarkdownReference>) {
        store?.load(references - loaded)
        val _ = loaded.addAll(references)
    }

    /** 利用者が画面を読み直したときに、題名と状態も読み直す */
    fun retry() = loaded.clear()
}

/** [blocks] が参照する Issue と PR を、まとめて読む */
@Composable
internal fun LoadReferences(
    blocks: List<MarkdownBlock>,
    records: ReferenceRecords,
) {
    val references = remember(blocks) { blocks.references() }
    if (!records.isLoaded(references)) LaunchedEffect(records, references) { records.load(references) }
}
