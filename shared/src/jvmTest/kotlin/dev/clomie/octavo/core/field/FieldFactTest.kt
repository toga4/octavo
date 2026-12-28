package dev.clomie.octavo.core.field

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.pick.AddFactLine
import dev.clomie.octavo.core.pick.EditableFactLines
import dev.clomie.octavo.core.pick.rememberFactEditing
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FieldFactTest {
    private val options = listOf("High", "Low").map { FieldOption(it, it) }
    private var field by mutableStateOf(Field("field", "Field", Field.Kind.Text))

    @Test
    fun writesText() =
        runComposeUiTest {
            show(Field.Kind.Text)

            add()
            onNodeWithText("Save").assertIsNotEnabled()
            onNodeWithContentDescription("Field").performTextInput(" 検索 ")
            onNodeWithText("Save").performClick()

            assertEquals(FieldValue.Text("検索"), value)
            onNodeWithText("検索").assertExists()
        }

    /** 数として読めない文は保存できない */
    @Test
    fun writesOnlyNumber() =
        runComposeUiTest {
            show(Field.Kind.Number, FieldValue.Number(3.0))

            edit()
            onNodeWithContentDescription("Field").performTextReplacement("3x")
            onNodeWithText("Save").assertIsNotEnabled()
            onNodeWithContentDescription("Field").performTextReplacement("5")
            onNodeWithText("Save").performClick()

            assertEquals(FieldValue.Number(5.0), value)
        }

    @Test
    fun clearsValue() =
        runComposeUiTest {
            show(Field.Kind.Number, FieldValue.Number(3.0))

            edit()
            onNodeWithText("Clear").performClick()

            assertEquals(null, value)
        }

    /** 日を押すと、すぐに変えて閉じる */
    @Test
    fun choosesDate() =
        runComposeUiTest {
            show(Field.Kind.Date, FieldValue.Date(LocalDate(2026, 2, 3)))

            edit()
            onNode(hasText("February 14, 2026", substring = true) and hasClickAction()).performClick()
            waitForIdle()

            assertEquals(FieldValue.Date(LocalDate(2026, 2, 14)), value)
            onNodeWithText("Clear").assertDoesNotExist()
        }

    /** 1 つだけの項目は、選ぶと入れ替わって閉じる */
    @Test
    fun replacesSingleOption() =
        runComposeUiTest {
            show(Field.Kind.Select(options, isMultiple = false), selected(0))

            edit()
            onNodeWithText("Low").performClick()

            assertEquals(selected(1), value)
        }

    /** いくつでも選べる項目は、続けて選べる。すべて外すと、値が無くなる */
    @Test
    fun togglesOptions() =
        runComposeUiTest {
            show(Field.Kind.Select(options, isMultiple = true), selected(0))

            edit()
            onNodeWithText("Low").performClick()
            assertEquals(selected(0, 1), value)
            repeat(2) { onAllOptions("High", "Low")[it]() }

            assertEquals(null, value)
        }

    private val value get() = field.value

    private fun selected(vararg indices: Int) = FieldValue.Selected(indices.map { options[it] })

    /** 選んだものは行にも並ぶため、一覧の中の、押せる方を押す */
    private fun ComposeUiTest.onAllOptions(vararg names: String): List<() -> Unit> =
        names.map { name ->
            { onNode(hasText(name) and hasClickAction() and hasAnyAncestor(isPopup())).performClick() }
        }

    private fun ComposeUiTest.add() {
        onNodeWithText("Add").performClick()
        onNodeWithText("Field").performClick()
    }

    private fun ComposeUiTest.edit() {
        onNodeWithContentDescription("Choose field").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.show(
        kind: Field.Kind,
        value: FieldValue? = null,
    ) {
        field = field.copy(kind = kind, value = value)
        setContent {
            OctavoTheme {
                val editing = rememberFactEditing()
                val facts = listOf(fieldFact(field, canSet = true) { field = field.copy(value = it) })
                Column {
                    EditableFactLines(facts, editing)
                    AddFactLine(facts, editing)
                }
            }
        }
    }
}
