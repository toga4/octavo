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
import androidx.compose.runtime.remember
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
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.NextMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Segment
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.settings.AppTheme
import dev.clomie.octavo.core.settings.DisplaySize
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.Pattern
import dev.clomie.octavo.core.time.TimePattern
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.time.Clock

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
        onSelectTheme = viewModel::selectTheme,
        onSelectSize = viewModel::selectSize,
        onSelectDatePattern = viewModel::selectDatePattern,
        onSelectTimePattern = viewModel::selectTimePattern,
        onSelectLineDisplay = viewModel::selectLineDisplay,
        onStepCodeSize = viewModel::stepCodeSize,
        onSelectCodeTheme = viewModel::selectCodeTheme,
        onSelectSwipeRight = viewModel::selectSwipeRight,
        onSelectSwipeLeft = viewModel::selectSwipeLeft,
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
    onSelectTheme: (AppTheme) -> Unit,
    onSelectSize: (DisplaySize) -> Unit,
    onSelectDatePattern: (DatePattern) -> Unit,
    onSelectTimePattern: (TimePattern) -> Unit,
    onSelectLineDisplay: (LineDisplay) -> Unit,
    onStepCodeSize: (Int) -> Unit,
    onSelectCodeTheme: (CodeTheme, isDark: Boolean) -> Unit,
    onSelectSwipeRight: (Triage) -> Unit,
    onSelectSwipeLeft: (Triage) -> Unit,
    onBack: () -> Unit,
    onOpenLinkSettings: () -> Unit,
    onOpenOrganizationAccess: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenRelease: (version: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()),
) {
    val display = state.display
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        NamedBar("Settings", onBack)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRetry = null) }
        // 低い画面でも、最後の行まで見られるようにする
        Column(Modifier.verticalScroll(rememberScrollState())) {
            ThemeRow(display.theme, onSelectTheme)
            HorizontalDivider(color = OctavoTheme.colors.line)
            SizeRow(display.size, onSelectSize)
            HorizontalDivider(color = OctavoTheme.colors.line)
            PatternRow(Glyph.Calendar, DateFormat(today), display.datePattern, onSelectDatePattern)
            HorizontalDivider(color = OctavoTheme.colors.line)
            PatternRow(Glyph.Clock, TimeFormat, display.timePattern, onSelectTimePattern)
            HorizontalDivider(color = OctavoTheme.colors.line)
            SettingRow(Glyph.Wrap, "Long lines") {
                SegmentedChoice(
                    options = listOf(Segment(LineDisplay.Wrap, "Wrap"), Segment(LineDisplay.Scroll, "Scroll")),
                    selected = display.lineDisplay,
                    onSelect = onSelectLineDisplay,
                )
            }
            HorizontalDivider(color = OctavoTheme.colors.line)
            CodeSizeRow(display.codeSize, onStepCodeSize)
            HorizontalDivider(color = OctavoTheme.colors.line)
            CodeThemeRow(display.codeThemes, onSelectCodeTheme)
            HorizontalDivider(color = OctavoTheme.colors.line)
            TriageRow(Glyph.Forward, "Swipe notifications right", state.inboxSwipes.right, onSelectSwipeRight)
            HorizontalDivider(color = OctavoTheme.colors.line)
            TriageRow(Glyph.Backward, "Swipe notifications left", state.inboxSwipes.left, onSelectSwipeLeft)
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(
                Glyph.Link,
                "Open GitHub links in Octavo",
                trailing = { CheckMark(state.opensLinks) },
                onClick = onOpenLinkSettings,
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(
                Glyph.Lock,
                "Organization access",
                trailing = { GlyphIcon(Glyph.External, contentDescription = null, tint = OctavoTheme.colors.subtle) },
                onClick = onOpenOrganizationAccess,
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(Glyph.Person, "Sign out", onClick = onSignOut)
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(Glyph.File, "Licenses", trailing = { NextMark() }, onClick = onOpenLicenses)
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActionRow(
                Glyph.Tag,
                "Version",
                trailing = { ValueLabel(state.version) },
                onClick = { onOpenRelease(state.version) },
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}

@Composable
private fun ThemeRow(
    selected: AppTheme,
    onSelect: (AppTheme) -> Unit,
) = SettingRow(Glyph.Contrast, "Theme") {
    SegmentedChoice(AppTheme.entries.map { Segment(it, it.name) }, selected, onSelect)
}

@Composable
private fun SizeRow(
    selected: DisplaySize,
    onSelect: (DisplaySize) -> Unit,
) = SettingRow(Glyph.Expand, "UI size") {
    SegmentedChoice(DisplaySize.entries.map { Segment(it, it.name) }, selected, onSelect)
}

/** 日付か時刻の書式。[kind] の例で、今の書式を見せる */
@Composable
private fun <P : Pattern> PatternRow(
    glyph: Glyph,
    kind: PatternKind<P>,
    pattern: P,
    onSelect: (P) -> Unit,
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    ActionRow(
        glyph,
        kind.title,
        trailing = { ValueLabel(kind.examplesOf(pattern).last()) },
        onClick = { isChoosing = true },
    )
    if (isChoosing) PatternSheet(kind, pattern, onSelect, onClose = { isChoosing = false })
}

@Composable
private fun CodeSizeRow(
    size: Int,
    onStep: (Int) -> Unit,
) = SettingRow(Glyph.Letters, "Code size") {
    GlyphButton(Glyph.Minus, "Smaller", { onStep(-1) })
    Text("$size", style = OctavoTheme.type.code(size.sp))
    GlyphButton(Glyph.Add, "Larger", { onStep(1) })
}

@Composable
private fun CodeThemeRow(
    themes: CodeThemes,
    onSelect: (CodeTheme, isDark: Boolean) -> Unit,
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    ActionRow(
        Glyph.Code,
        "Code theme",
        trailing = { ValueLabel(themes.of(OctavoTheme.colors.isDark).label) },
        onClick = { isChoosing = true },
    )
    if (isChoosing) CodeThemeSheet(themes, onSelect, onClose = { isChoosing = false })
}

/** 通知を滑らせたときに起きること。押すと、選ぶメニューを開く */
@Composable
private fun TriageRow(
    glyph: Glyph,
    label: String,
    selected: Triage,
    onSelect: (Triage) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    ActionRow(
        glyph,
        label,
        onClick = { isOpen = true },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(selected.label, style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
                MenuMark(tint = OctavoTheme.colors.subtle)
                ChoiceMenu(
                    isOpen,
                    Triage.entries.map { triage ->
                        MenuChoice(triage, triage.label, isCurrent = triage == selected) {
                            GlyphIcon(triage.glyph, null)
                        }
                    },
                    onClose = { isOpen = false },
                    onSelect = onSelect,
                )
            }
        },
    )
}

/** 今の値。押すと、選び直すか詳しく見られることを示す */
@Composable
private fun RowScope.ValueLabel(value: String) {
    Text(value, style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
    NextMark()
}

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
                .padding(horizontal = ScreenEdge),
    ) {
        GlyphIcon(glyph, contentDescription = null, tint = OctavoTheme.colors.subtle)
        Text(label, style = OctavoTheme.type.item, modifier = Modifier.weight(1f))
        trailing()
    }
}
