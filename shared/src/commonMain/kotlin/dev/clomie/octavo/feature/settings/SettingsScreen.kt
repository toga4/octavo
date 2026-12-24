package dev.clomie.octavo.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenLinkSettings: () -> Unit,
    onOpenOrganizationAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    SettingsScreen(
        state = state,
        onBack = onBack,
        onOpenLinkSettings = onOpenLinkSettings,
        onOpenOrganizationAccess = onOpenOrganizationAccess,
        onSignOut = viewModel::signOut,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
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
        ActionRow(
            Glyph.Link,
            "PR のリンクを Octavo で開く",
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
    }
}

@Composable
private fun ActionRow(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 44.dp)
                .padding(horizontal = 14.dp),
    ) {
        GlyphIcon(glyph, contentDescription = null, tint = colors.subtle)
        Text(label, style = OctavoTheme.type.item, modifier = Modifier.weight(1f))
        trailing()
    }
}
