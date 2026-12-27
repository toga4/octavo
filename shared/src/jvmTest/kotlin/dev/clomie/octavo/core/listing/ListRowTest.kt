package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.height
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class ListRowTest {
    /** 行の高さがボタンで決まると、文字の下だけが広く空く */
    @Test
    fun keepsHeightWithButton() =
        runComposeUiTest {
            setContent {
                OctavoTheme {
                    Column {
                        for (hasButton in listOf(false, true)) {
                            ListRow(
                                now,
                                now,
                                onClick = {},
                                icon = {},
                                title = { Text("Title", style = OctavoTheme.type.item) },
                                modifier = Modifier.testTag("$hasButton"),
                                end = if (hasButton) ({ GlyphButton(Glyph.Check, "Mark as done", {}) }) else null,
                            ) { Text("web #1", style = OctavoTheme.type.meta) }
                        }
                    }
                }
            }

            val (plain, withButton) = listOf("false", "true").map { onNodeWithTag(it).getBoundsInRoot().height }
            assertEquals(plain, withButton)
        }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
}
