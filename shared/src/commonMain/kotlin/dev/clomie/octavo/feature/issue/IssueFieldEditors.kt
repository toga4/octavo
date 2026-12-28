package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.MenuButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.TextBox
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.time.englishCalendar
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** 文の項目を書く欄 */
@Composable
internal fun TextEditor(
    field: IssueField,
    onSet: (FieldValue?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = ValueEditor(
    field,
    initial = (field.value as? FieldValue.Text)?.text.orEmpty(),
    KeyboardType.Text,
    parse = { text -> FieldValue.Text(text).takeIf { text.isNotEmpty() } },
    onSet,
    onClose,
    modifier,
)

/** 数の項目を書く欄。数として読めない文は保存できない */
@Composable
internal fun NumberEditor(
    field: IssueField,
    onSet: (FieldValue?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = ValueEditor(
    field,
    initial = field.value?.toString().orEmpty(),
    KeyboardType.Decimal,
    parse = { text -> text.toDoubleOrNull()?.takeIf(Double::isFinite)?.let(FieldValue::Number) },
    onSet,
    onClose,
    modifier,
)

@Composable
private fun ValueEditor(
    field: IssueField,
    initial: String,
    keyboardType: KeyboardType,
    /** 保存できない文なら null を返す */
    parse: (String) -> FieldValue?,
    onSet: (FieldValue?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val text = rememberTextFieldState(initial)
    val value = parse(text.text.toString().trim())
    val canSave = value != null && value != field.value
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val onSave = {
        onClose()
        onSet(value)
    }
    TextBox(
        text,
        label = field.name,
        hint = field.name,
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).focusRequester(focus),
        KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
        onDone = { if (canSave) onSave() },
    )
    HorizontalDivider(color = OctavoTheme.colors.line)
    MenuButton("Save", Glyph.Check, onSave, enabled = canSave)
    ClearButton(field, onSet, onClose)
}

/** 日付の項目を選ぶカレンダー。日を押すと、すぐに変える */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateEditor(
    field: IssueField,
    onSet: (FieldValue?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val current = (field.value as? FieldValue.Date)?.date
    val state = remember { DatePickerState(englishCalendar, initialSelectedDateMillis = current?.toMillis()) }
    val chosen = state.selectedDateMillis?.let(::dateOf)
    val currentOnChoose by rememberUpdatedState { date: LocalDate ->
        if (date != current) {
            onClose()
            onSet(FieldValue.Date(date))
        }
    }
    LaunchedEffect(chosen) { chosen?.let { currentOnChoose(it) } }
    DatePicker(
        state,
        Modifier.height(CalendarHeight),
        colors = DatePickerDefaults.colors(containerColor = OctavoTheme.colors.raised),
        title = null,
        headline = null,
        showModeToggle = false,
    )
    ClearButton(field, onSet, onClose)
}

/** 値が無ければ見せない */
@Composable
private fun ClearButton(
    field: IssueField,
    onSet: (FieldValue?) -> Unit,
    onClose: () -> Unit,
) {
    if (field.value == null) return
    MenuButton(
        "Clear",
        Glyph.Close,
        onClick = {
            onClose()
            onSet(null)
        },
    )
}

/**
 * 月の名前・曜日・6 週分の日の高さ。
 *
 * メニューは中身の高さを前もって尋ねるが、カレンダーの中の一覧は答えられずに例外を投げる。そのため、高さを決めておく。
 */
private val CalendarHeight = 392.dp

/** Material のカレンダーは、日付を UTC の 0 時で表す */
private fun LocalDate.toMillis(): Long = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

private fun dateOf(millis: Long): LocalDate = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
