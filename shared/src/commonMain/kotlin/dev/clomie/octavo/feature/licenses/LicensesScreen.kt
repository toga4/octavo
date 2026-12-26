package dev.clomie.octavo.feature.licenses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

@Composable
fun LicensesRoute(
    viewModel: LicensesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LicensesScreen(state, viewModel::toggle, onBack, modifier)
}

/** アプリに入っているソフトウェアの一覧。押すと、行の下にライセンスの文を開く */
@Composable
fun LicensesScreen(
    state: LicensesUiState,
    onToggle: (Software) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "戻る", onBack)
            Text("ライセンス", style = OctavoTheme.type.heading)
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        SelectionContainer {
            LazyColumn(Modifier.fillMaxSize()) {
                for (software in state.software) {
                    val opened = state.opened?.takeIf { it.software == software }
                    val key = "${software.name}:${software.version}"
                    stickyHeader(key = key, contentType = "software") {
                        DisableSelection { SoftwareRow(software, opened != null, onClick = { onToggle(software) }) }
                    }
                    if (opened != null) {
                        itemsIndexed(
                            opened.paragraphs,
                            key = { index, _ -> "$key:$index" },
                            contentType = { _, _ -> "paragraph" },
                        ) { _, paragraph ->
                            Text(
                                paragraph,
                                style = OctavoTheme.type.body,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                            )
                        }
                        item(key = "$key:end", contentType = "end") {
                            HorizontalDivider(color = OctavoTheme.colors.line, modifier = Modifier.padding(top = 5.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoftwareRow(
    software: Software,
    isOpen: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(Modifier.background(if (isOpen) colors.surface else colors.background)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (isOpen) "たたむ" else "開く", role = Role.Button, onClick = onClick)
                    .heightIn(min = 38.dp)
                    .padding(horizontal = 14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    software.name,
                    style = OctavoTheme.type.item,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    software.version.orEmpty(),
                    style = OctavoTheme.type.metaCode,
                    color = colors.subtle,
                    maxLines = 1,
                )
            }
            Text(software.license, style = OctavoTheme.type.meta, color = colors.subtle, maxLines = 1)
            GlyphIcon(
                if (isOpen) Glyph.Down else Glyph.Next,
                contentDescription = null,
                size = 14.dp,
                tint = colors.subtle,
                strokeWidth = 2.4f,
            )
        }
        HorizontalDivider(color = colors.line)
    }
}
