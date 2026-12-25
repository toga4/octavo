package dev.clomie.octavo.feature.runs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SwitchMark
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.MeasuredBox
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu
import kotlinx.coroutines.flow.drop

/** ワークフローが決めた入力欄を、種類に合った部品で見せる */
@Composable
internal fun InputField(
    input: WorkflowInput,
    state: DispatchUiState,
    onPerform: (DispatchAction) -> Unit,
) {
    val value = state.valueOf(input)

    fun write(next: String) = onPerform(DispatchAction.Write(input, next))
    when (val kind = input.kind) {
        is WorkflowInput.Kind.Text -> {
            TextInput(input, value, KeyboardType.Text, ::write)
        }

        is WorkflowInput.Kind.Number -> {
            TextInput(input, value, KeyboardType.Decimal, ::write)
        }

        is WorkflowInput.Kind.Toggle -> {
            ToggleInput(input, isOn = value.toBoolean()) { write("$it") }
        }

        is WorkflowInput.Kind.Options -> {
            if (kind.values.size <= MAX_PILLS) {
                Labeled(input) { Pills(kind.values, value, ::write) }
            } else {
                var word by remember { mutableStateOf("") }
                PickInput(
                    input,
                    value,
                    Choices(kind.values.map(::NameChoice).filter { it.matches(word) }, isSearching = false),
                    onFind = { word = it },
                    ::write,
                )
            }
        }

        is WorkflowInput.Kind.Environment -> {
            PickInput(
                input,
                value,
                state.environments,
                onFind = { onPerform(DispatchAction.FindEnvironments(it)) },
                ::write,
            )
        }
    }
}

@Composable
private fun TextInput(
    input: WorkflowInput,
    value: String,
    keyboardType: KeyboardType,
    onWrite: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    val text = rememberTextFieldState(value)
    val currentOnWrite by rememberUpdatedState(onWrite)
    LaunchedEffect(text) { snapshotFlow { "${text.text}" }.drop(1).collect { currentOnWrite(it) } }
    Labeled(input) {
        BasicTextField(
            state = text,
            textStyle = OctavoTheme.type.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.mark),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = input.label },
            decorator = { field ->
                Box(Modifier.field(), contentAlignment = Alignment.CenterStart) {
                    // 空のまま実行すると、GitHub が既定の値を使う
                    if (text.text.isEmpty()) {
                        Text(input.default, style = OctavoTheme.type.body, color = colors.subtle, maxLines = 1)
                    }
                    field()
                }
            },
        )
    }
}

@Composable
private fun ToggleInput(
    input: WorkflowInput,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(isOn, role = Role.Switch, onValueChange = onChange)
                .heightIn(min = 40.dp),
    ) {
        InputLabel(input, Modifier.weight(1f))
        SwitchMark(isOn)
    }
}

/** 数の少ない選択肢を、すべて見せて選ぶ */
@Composable
private fun Pills(
    values: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier.selectableGroup(),
    ) {
        values.forEach { value ->
            val isOn = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .then(
                            if (isOn) {
                                Modifier.background(colors.text)
                            } else {
                                Modifier
                                    .border(1.dp, colors.line, CircleShape)
                            },
                        ).selectable(isOn, role = Role.RadioButton) { onSelect(value) }
                        .heightIn(min = 34.dp)
                        .padding(horizontal = 14.dp),
            ) {
                Text(value, style = OctavoTheme.type.label, color = if (isOn) colors.background else colors.text)
            }
        }
    }
}

@Composable
private fun PickInput(
    input: WorkflowInput,
    value: String,
    choices: Choices<NameChoice>,
    onFind: (String) -> Unit,
    onWrite: (String) -> Unit,
) = Labeled(input) {
    PickButton(value.ifEmpty { null }?.let(::NameChoice), choices, input.label, onFind, onPick = { onWrite(it.name) })
}

/** 名前の付いた欄を押すと、検索欄のある一覧を開く */
@Composable
internal fun PickField(
    value: NameChoice,
    choices: Choices<NameChoice>,
    name: String,
    onFind: (String) -> Unit,
    onPick: (NameChoice) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(name, style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle)
    PickButton(value, choices, name, onFind, onPick)
}

@Composable
private fun PickButton(
    value: NameChoice?,
    choices: Choices<NameChoice>,
    name: String,
    onFind: (String) -> Unit,
    onPick: (NameChoice) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    MeasuredBox { width ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(FieldShape)
                    .clickable(onClickLabel = "${name}を選ぶ", role = Role.DropdownList) { isOpen = true }
                    .field(),
        ) {
            Text(
                value?.name.orEmpty(),
                style = OctavoTheme.type.body,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f),
            )
            GlyphIcon(Glyph.Down, null, size = 12.dp, strokeWidth = 3f)
        }
        PickMenu(
            isOpen,
            Pick(
                picked = listOfNotNull(value),
                choices = choices,
                onFind = onFind,
                onPick = {
                    isOpen = false
                    onPick(it)
                },
            ),
            hint = name,
            width,
            onClose = { isOpen = false },
        ) { ChoiceLabel(it.name) }
    }
}

@Composable
private fun Labeled(
    input: WorkflowInput,
    field: @Composable () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    InputLabel(input)
    field()
}

/** 欄の説明と、ワークフローの中での名前。必須の欄には印を付ける */
@Composable
private fun InputLabel(
    input: WorkflowInput,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Text(
        buildAnnotatedString {
            append(input.label)
            if (input.isRequired) withStyle(SpanStyle(color = colors.removed)) { append(" *") }
            if (input.description != null) {
                withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) {
                    append("  ${input.name}")
                }
            }
        },
        style = OctavoTheme.type.label,
        modifier = modifier,
    )
}

private val WorkflowInput.label: String get() = description ?: name

@Composable
private fun Modifier.field(): Modifier =
    fillMaxWidth()
        .background(OctavoTheme.colors.background, FieldShape)
        .border(1.dp, OctavoTheme.colors.line, FieldShape)
        .heightIn(min = 40.dp)
        .padding(horizontal = 12.dp)

private val FieldShape = RoundedCornerShape(8.dp)

/** 選択肢がこれより多ければ、検索欄のある一覧から選ぶ */
private const val MAX_PILLS = 5
