package dev.clomie.octavo.core.artifact

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.listing.SubtleText
import dev.clomie.octavo.core.relation.RelatedLines

/** Issue か PR に添えたもの。押すと、リンクは先のページを、ほかは [onOpen] で中身を開く */
@Composable
fun ItemArtifactLines(
    artifacts: List<ItemArtifact>,
    onOpen: (ItemArtifactRef) -> Unit,
    modifier: Modifier = Modifier,
    /** 今の先頭のコミット。Issue には無い */
    headCommit: String? = null,
) = RelatedLines(artifacts, modifier) { artifact ->
    val uriHandler = LocalUriHandler.current
    val link = artifact.kind as? ItemArtifact.Kind.Link
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    if (link != null) uriHandler.openUri(link.url) else onOpen(artifact.ref)
                }.heightIn(min = 35.dp),
    ) {
        GlyphIcon(artifact.kind.glyph, artifact.kind.label, tint = OctavoTheme.colors.subtle)
        Text(
            artifact.name,
            style = OctavoTheme.type.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (artifact.commit != null && artifact.commit != headCommit) SubtleText("Outdated")
    }
}

private val ItemArtifact.Kind.glyph: Glyph
    get() =
        when (this) {
            is ItemArtifact.Kind.Link -> Glyph.Link
            ItemArtifact.Kind.Page -> Glyph.Code
            ItemArtifact.Kind.Document, ItemArtifact.Kind.Other -> Glyph.File
        }

private val ItemArtifact.Kind.label: String
    get() =
        when (this) {
            is ItemArtifact.Kind.Link -> "Link"
            ItemArtifact.Kind.Page -> "HTML artifact"
            ItemArtifact.Kind.Document, ItemArtifact.Kind.Other -> "Artifact"
        }
