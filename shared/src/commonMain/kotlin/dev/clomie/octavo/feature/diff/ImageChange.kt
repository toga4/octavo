package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.code.isImagePath
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.ImagesBlock
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownImage

/** 画像の、変更の前と後。足した画像では前が、消した画像では後が null になる */
internal data class ImageChange(
    val before: CodePlace?,
    val after: CodePlace?,
)

/** 文の差分が無い画像。SVG は、GitHub が文の差分を返すため含まない */
private val DiffFile.isImage: Boolean get() = hunks == null && isImagePath(path)

/** 変更の前と後の、前の画像がある */
internal val DiffFile.hasOldImage: Boolean get() = isImage && change != DiffFile.Change.Added

/** [file] が画像なら、その変更の前と後 */
internal fun DiffUiState.imageChangeOf(file: DiffFile): ImageChange? =
    if (file.isImage) file.imageChange(subject.repository, baseCommit, headCommit) else null

private fun DiffFile.imageChange(
    repository: RepositoryRef,
    baseCommit: String?,
    headCommit: String,
) = ImageChange(
    before =
        baseCommit
            ?.takeIf { change != DiffFile.Change.Added }
            ?.let { CodePlace(repository, it, previousPath ?: path) },
    after = if (change == DiffFile.Change.Removed) null else CodePlace(repository, headCommit, path),
)

/** 並べる行が無いファイル。画像なら、変更の前と後を見せる */
@Composable
internal fun FileWithoutLines(
    state: DiffUiState,
    file: DiffFile,
    actions: RowActions,
) {
    val image = state.imageChangeOf(file)
    when {
        file.isSpaceOnly -> SpaceOnlyRow()
        image != null -> ImageChangeRow(image, actions.markdown)
        else -> BrowserRow("Large or binary file") { actions.onOpenInBrowser(state.subject.url) }
    }
}

/** 変更の前と後の画像を、GitHub の Web と同じ言葉を付けて、左右に並べる。押すと、画面いっぱいに広げる */
@Composable
private fun ImageChangeRow(
    change: ImageChange,
    actions: MarkdownActions,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenEdge, vertical = 8.dp),
) {
    val colors = OctavoTheme.colors
    change.before?.let { LabeledImage("Deleted", colors.removed, it, actions, Modifier.weight(1f)) }
    change.after?.let { LabeledImage("Added", colors.added, it, actions, Modifier.weight(1f)) }
}

@Composable
private fun LabeledImage(
    label: String,
    color: Color,
    place: CodePlace,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) = Column(modifier, Arrangement.spacedBy(5.dp)) {
    Text(label, style = OctavoTheme.type.label, color = color)
    ImagesBlock(MarkdownBlock.Images(listOf(MarkdownImage(place.rawUrl, "$label: ${place.name}"))), actions)
}

/** 空白だけの変更を隠したため、変えた行が残らなかった。言葉は GitHub の Web と同じ */
@Composable
private fun SpaceOnlyRow() =
    Text(
        "Whitespace-only changes",
        style = OctavoTheme.type.body,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = ScreenEdge, vertical = 10.dp),
    )
