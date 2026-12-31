package dev.clomie.octavo.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.BottomSheet
import dev.clomie.octavo.core.design.ChoiceLine
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TextBox
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.DateSymbol
import dev.clomie.octavo.core.time.toShortDateText
import kotlinx.datetime.LocalDate

/** 日付の書式を、例を見て選ぶ画面。下から開く */
@Composable
internal fun DateFormatSheet(
    pattern: DatePattern,
    today: LocalDate,
    onSelect: (DatePattern) -> Unit,
    onClose: () -> Unit,
) = BottomSheet(onClose) {
    // 選べる書式と同じものを入力している間も、欄を閉じない
    var isWriting by rememberSaveable { mutableStateOf(pattern !in DatePattern.Presets) }
    Row(Modifier.padding(start = ScreenEdge, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Date format", Modifier.weight(1f), style = OctavoTheme.type.heading)
        GlyphButton(Glyph.Close, "Close", onClose)
    }
    Column(
        Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(start = ScreenEdge, end = ScreenEdge, bottom = 20.dp),
    ) {
        ExampleRow(
            "This year",
            "Other years",
            Modifier.padding(start = ChoiceIndent),
            OctavoTheme.type.meta,
            OctavoTheme.colors.subtle,
        )
        Column(Modifier.selectableGroup()) {
            DatePattern.Presets.forEach { preset ->
                ChoiceLine(
                    isSelected = !isWriting && preset == pattern,
                    onSelect = {
                        isWriting = false
                        onSelect(preset)
                    },
                    Modifier.heightIn(min = 40.dp),
                ) { ExampleRow(preset.exampleOfThisYear(today), preset.exampleOfLastYear(today)) }
            }
            ChoiceLine(isWriting, onSelect = { isWriting = true }, Modifier.fillMaxWidth().heightIn(min = 40.dp)) {
                Text("Custom", style = OctavoTheme.type.body)
            }
        }
        if (isWriting) PatternEditor(pattern, today, onSelect, Modifier.padding(start = ChoiceIndent))
    }
}

/** 今年の日付と、ほかの年の日付 */
@Composable
private fun ExampleRow(
    thisYear: String,
    otherYear: String,
    modifier: Modifier = Modifier,
    style: TextStyle = OctavoTheme.type.body,
    color: Color = OctavoTheme.colors.text,
) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(thisYear, Modifier.weight(1f), style = style, color = color)
    Text(otherYear, Modifier.weight(1f), style = style, color = color)
}

/** 書式を入力する欄。書式として読める間は、入力するたびに選ぶ */
@Composable
private fun PatternEditor(
    pattern: DatePattern,
    today: LocalDate,
    onSelect: (DatePattern) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val field = rememberTextFieldState(pattern.text)
    val text = field.text.trim().toString()
    val problem = DatePattern.problemIn(text)
    val currentOnSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(text) { if (problem == null) currentOnSelect(DatePattern(text)) }
    TextBox(
        field,
        "Custom date format",
        DatePattern.Default.text,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
    )
    if (problem == null) {
        val written = DatePattern(text)
        ExampleRow(written.exampleOfThisYear(today), written.exampleOfLastYear(today))
    } else {
        Text(problem, style = OctavoTheme.type.body, color = OctavoTheme.colors.removed)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DateSymbol.entries.forEach { SymbolNote(it.letters, it.write(today.exampleOfThisYear())) }
        SymbolNote("[ ]", "Only for other years")
    }
}

/** 記号と、それで書けるもの */
@Composable
private fun SymbolNote(
    symbol: String,
    meaning: String,
    modifier: Modifier = Modifier,
) = Row(modifier, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
    Text(symbol, style = OctavoTheme.type.metaCode)
    Text(meaning, style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle)
}

internal fun DatePattern.exampleOfLastYear(today: LocalDate) =
    LocalDate(today.year - 1, 11, 30).toShortDateText(today, this)

private fun DatePattern.exampleOfThisYear(today: LocalDate) = today.exampleOfThisYear().toShortDateText(today, this)

/** 月と日を 0 で埋めるかどうかが分かるように、1 桁の月と日にする */
private fun LocalDate.exampleOfThisYear() = LocalDate(year, 3, 5)

/** [ChoiceLine] の印の幅と、印から中身までの間 */
private val ChoiceIndent = 26.dp
