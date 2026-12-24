package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.settings.DisplaySettings

@Composable
fun DiffRoute(
    viewModel: DiffViewModel,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.displaySettings.collectAsStateWithLifecycle()
    DiffScreen(state, settings, viewModel::perform, onBack, onOpenInBrowser, modifier)
}

@Composable
fun DiffScreen(
    state: DiffUiState,
    settings: DisplaySettings,
    onPerform: (DiffAction) -> Unit,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var lineDisplay by rememberSaveable { mutableStateOf(settings.lineDisplay) }
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        TitleBar(state, onBack)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRetry = { onPerform(DiffAction.Load) }) }
        Box(Modifier.weight(1f)) {
            FileList(state, lineDisplay, settings.codeSize, onPerform, onOpenInBrowser)
            if (state.progress.isLoading) {
                GlyphIcon(
                    Glyph.Running,
                    "読み込み中",
                    Modifier.align(Alignment.Center),
                    size = 24.dp,
                    tint = OctavoTheme.colors.subtle,
                )
            }
            Toolbar(Modifier.align(Alignment.BottomEnd)) {
                LineDisplayButton(lineDisplay, onChange = { lineDisplay = it })
            }
        }
    }
}

@Composable
private fun TitleBar(
    state: DiffUiState,
    onBack: () -> Unit,
) {
    Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "PR の概要に戻る", onBack, glyphSize = 19.dp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = OctavoTheme.colors.subtle, fontWeight = FontWeight.Normal)) {
                    append("#${state.ref.number} ")
                }
                append(state.title)
            },
            style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
