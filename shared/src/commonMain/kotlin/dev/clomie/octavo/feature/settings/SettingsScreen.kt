package dev.clomie.octavo.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.settings.LineDisplay

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenLinkSettings: () -> Unit,
    onOpenOrganizationAccess: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenRelease: (version: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    SettingsScreen(
        state = state,
        onSelectLineDisplay = viewModel::selectLineDisplay,
        onStepCodeSize = viewModel::stepCodeSize,
        onSelectCodeTheme = viewModel::selectCodeTheme,
        onBack = onBack,
        onOpenLinkSettings = onOpenLinkSettings,
        onOpenOrganizationAccess = onOpenOrganizationAccess,
        onOpenLicenses = onOpenLicenses,
        onOpenRelease = onOpenRelease,
        onSignOut = viewModel::signOut,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onSelectLineDisplay: (LineDisplay) -> Unit,
    onStepCodeSize: (Int) -> Unit,
    onSelectCodeTheme: (CodeTheme, isDark: Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenLinkSettings: () -> Unit,
    onOpenOrganizationAccess: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenRelease: (version: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val display = state.display
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "戻る", onBack)
            Text("設定", style = OctavoTheme.type.heading)
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRetry = null) }
        // 低い画面でも、最後の行まで見られるようにする
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SettingRow(Glyph.Wrap, "長い行") {
                SegmentedChoice(
                    options = listOf(LineDisplay.Wrap to "折り返し", LineDisplay.Scroll to "横送り"),
                    selected = display.lineDisplay,
                    onSelect = onSelectLineDisplay,
                )
            }
            HorizontalDivider(color = OctavoTheme.colors.line)
            SettingRow(Glyph.Letters, "コードの文字") {
                GlyphButton(Glyph.Minus, "小さく", { onStepCodeSize(-1) })
                Text("${display.codeSize}", style = OctavoTheme.type.code(display.codeSize.sp))
                GlyphButton(Glyph.Add, "大きく", { onStepCodeSize(1) })
            }
            HorizontalDivider(color = OctavoTheme.colors.line)
            CodeThemeRow(display.codeThemes, onSelectCodeTheme)
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(
                Glyph.Link,
                "PR と Issue のリンクを Octavo で開く",
                trailing = { CheckMark(state.opensLinks) },
                onClick = onOpenLinkSettings,
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(
                Glyph.Lock,
                "組織のアクセス",
                trailing = { GlyphIcon(Glyph.External, contentDescription = null, tint = OctavoTheme.colors.subtle) },
                onClick = onOpenOrganizationAccess,
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(Glyph.Person, "ログアウト", onClick = onSignOut)
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(Glyph.File, "ライセンス", trailing = { NextIcon() }, onClick = onOpenLicenses)
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(
                Glyph.Tag,
                "バージョン",
                trailing = { ValueLabel(state.version) },
                onClick = { onOpenRelease(state.version) },
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}

@Composable
private fun CodeThemeRow(
    themes: CodeThemes,
    onSelect: (CodeTheme, isDark: Boolean) -> Unit,
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    ActionRow(
        Glyph.Code,
        "コードの配色",
        trailing = { ValueLabel(themes.of(OctavoTheme.colors.isDark).label) },
        onClick = { isChoosing = true },
    )
    if (isChoosing) CodeThemeSheet(themes, onSelect, onClose = { isChoosing = false })
}

/** 今の値。押すと、選び直すか詳しく見られることを示す */
@Composable
private fun RowScope.ValueLabel(value: String) {
    Text(value, style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
    NextIcon()
}

@Composable
private fun NextIcon() =
    GlyphIcon(
        Glyph.Next,
        contentDescription = null,
        size = 14.dp,
        tint = OctavoTheme.colors.subtle,
        strokeWidth = 2.4f,
    )

@Composable
private fun ActionRow(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) = SettingRow(glyph, label, Modifier.clickable(role = Role.Button, onClick = onClick), trailing)

@Composable
private fun SettingRow(
    glyph: Glyph,
    label: String,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(horizontal = 14.dp),
    ) {
        GlyphIcon(glyph, contentDescription = null, tint = OctavoTheme.colors.subtle)
        Text(label, style = OctavoTheme.type.item, modifier = Modifier.weight(1f))
        trailing()
    }
}
