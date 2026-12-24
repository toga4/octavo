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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay

@Composable
fun SettingsScreen(
    display: DisplaySettings,
    onChangeDisplay: (DisplaySettings) -> Unit,
    opensLinks: Boolean,
    onBack: () -> Unit,
    onOpenLinkSettings: () -> Unit,
    onOpenOrganizationAccess: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "戻る", onBack)
            Text("設定", style = OctavoTheme.type.heading)
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        SettingRow(Glyph.Wrap, "長い行") {
            SegmentedChoice(
                options = listOf(LineDisplay.Wrap to "折り返し", LineDisplay.Scroll to "横送り"),
                selected = display.lineDisplay,
                onSelect = { onChangeDisplay(display.copy(lineDisplay = it)) },
            )
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        SettingRow(Glyph.Letters, "コードの文字") {
            GlyphButton(Glyph.Minus, "小さく", { onChangeDisplay(display.withCodeSize(display.codeSize - 1)) })
            Text("${display.codeSize}", style = OctavoTheme.type.code(display.codeSize.sp))
            GlyphButton(Glyph.Add, "大きく", { onChangeDisplay(display.withCodeSize(display.codeSize + 1)) })
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        ActionRow(
            Glyph.Link,
            "PR のリンクを Octavo で開く",
            trailing = { CheckMark(opensLinks) },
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
    }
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
                .padding(horizontal = 14.dp),
    ) {
        GlyphIcon(glyph, contentDescription = null, tint = OctavoTheme.colors.subtle)
        Text(label, style = OctavoTheme.type.item, modifier = Modifier.weight(1f))
        trailing()
    }
}
