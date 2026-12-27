package dev.clomie.octavo.core.pick

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.FactLabel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.MenuPanel
import dev.clomie.octavo.core.design.MenuRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/**
 * 担当者やラベルのように、題名の下に並べる属性。
 *
 * 値があれば [EditableFactLines] が 1 行で並べる。まだ無ければ行を並べず、[AddFactLine] から選ぶ。
 * 値の無い行で、本文が下へ押し出されないようにするためである。
 * 親の Issue のように、押すと開く行を別に並べるものは、値があっても [hasLine] を false にし、[AddFactLine] から変える。
 */
class EditableFact(
    val glyph: Glyph,
    val name: String,
    /** 1 行に並べる値がある */
    val hasLine: Boolean,
    /** 変えられないときは null */
    val editor: FactEditor?,
    /** アイコンの色。null なら、ほかの行と同じにする */
    val tint: Color? = null,
    /** 値だけでは何の行か分からない */
    val showsName: Boolean = false,
    /** [content] に並べるものの間 */
    val gap: Dp = 11.dp,
    /** ほかの属性と見分ける値。名前が重なりうるときに渡す */
    val key: String = name,
    val content: @Composable FlowRowScope.() -> Unit = {},
)

/** 属性を変えるために、行の下に開くもの */
class FactEditor(
    /** 値は 1 つだけで、変え終えると閉じる */
    val isSingle: Boolean,
    val body: @Composable (onClose: () -> Unit, modifier: Modifier) -> Unit,
)

/** 一覧から選ぶ [EditableFact]。変えられないときは、[pick] を null にする */
fun <T : Choice> pickFact(
    glyph: Glyph,
    name: String,
    hasLine: Boolean,
    pick: Pick<T>?,
    /** 一覧の項目の描き方 */
    item: @Composable RowScope.(T) -> Unit,
    /** 検索欄に薄く見せる文 */
    hint: String = "Find by name",
    tint: Color? = null,
    showsName: Boolean = false,
    gap: Dp = 11.dp,
    key: String = name,
    content: @Composable FlowRowScope.() -> Unit = {},
): EditableFact {
    val editor =
        pick?.let {
            FactEditor(it.isSingle) { onClose, modifier -> PickList(it, hint, item, onClose, modifier) }
        }
    return EditableFact(glyph, name, hasLine, editor, tint, showsName, gap, key, content)
}

/** 開いている一覧と、その属性 */
@Stable
class FactEditing {
    /** [AddFactLine] の一覧を開いている */
    internal var isAdding by mutableStateOf(false)
        private set

    /** [AddFactLine] で選んだ属性の [EditableFact.key] */
    private var added by mutableStateOf<String?>(null)

    /** 行の下に一覧を開いている属性の [EditableFact.key] */
    private var line by mutableStateOf<String?>(null)

    internal fun startAdding() {
        added = null
        isAdding = true
    }

    internal fun choose(fact: EditableFact) {
        added = fact.key
    }

    /** 閉じる動きの間も同じ一覧を見せるため、[added] は次に開くまで残す */
    internal fun stopAdding() {
        isAdding = false
    }

    internal fun chosenIn(facts: List<EditableFact>): EditableFact? = facts.find { it.key == added }

    internal fun openLine(fact: EditableFact) {
        line = fact.key
    }

    internal fun closeLine() {
        line = null
    }

    internal fun isOpen(fact: EditableFact): Boolean = line == fact.key

    /**
     * [fact] を行にして並べる。
     *
     * 開いている一覧が動いたり消えたりしないように、足している途中のものは並べず、値をすべて外しても一覧を閉じるまでは残す。
     */
    internal fun showsLine(fact: EditableFact): Boolean =
        isOpen(fact) || (fact.hasLine && !(isAdding && fact.key == added))
}

@Composable
fun rememberFactEditing(): FactEditing = remember { FactEditing() }

/** 並べる行か、足せる属性がある */
fun List<EditableFact>.isNotBlank(): Boolean = any { it.hasLine || it.editor != null }

/** [facts] のうち、並べる値のあるものを並べる */
@Composable
fun EditableFactLines(
    facts: List<EditableFact>,
    editing: FactEditing,
) = facts.filter(editing::showsLine).forEach { fact ->
    // 前の行が消えても、開いている一覧が隣の行に移らないようにする
    key(fact.key) { EditableFactLine(fact, editing) }
}

/**
 * 左端にアイコンを置き、その右で値を折り返す行。
 *
 * 変えられるときは右端に印を置く。行のどこを押しても、行の下に、行と同じ幅の一覧を開く。
 */
@Composable
private fun EditableFactLine(
    fact: EditableFact,
    editing: FactEditing,
    modifier: Modifier = Modifier,
) {
    val editor = fact.editor
    val press =
        editor?.let { Modifier.clickable(role = Role.DropdownList) { editing.openLine(fact) } } ?: Modifier
    MeasuredBox(modifier) { width ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().then(press).heightIn(min = LineHeight),
        ) {
            FactLabel(fact.glyph, fact.name, fact.showsName, tint = fact.tint ?: OctavoTheme.colors.subtle)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(fact.gap),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                content = fact.content,
            )
            if (editor != null) EditMark(editor, "Choose ${fact.name.lowercase()}")
        }
        if (editor != null) {
            MenuPanel(editing.isOpen(fact), editing::closeLine) {
                editor.body(editing::closeLine, Modifier.width(width))
            }
        }
    }
}

/** いくつでも選べるものには「+」を、1 つだけを選ぶものには、選ぶメニューと同じ印を付ける */
@Composable
private fun EditMark(
    editor: FactEditor,
    description: String,
) {
    if (editor.isSingle) {
        MenuMark(Modifier.semantics { contentDescription = description })
    } else {
        GlyphIcon(Glyph.Add, description, size = 14.dp)
    }
}

/** [facts] のうち、行を並べていないものを選ぶ行。押すと属性の一覧を開き、続けて、選んだ属性の候補を同じ所に開く */
@Composable
fun AddFactLine(
    facts: List<EditableFact>,
    editing: FactEditing,
    modifier: Modifier = Modifier,
) {
    val addable = facts.filter { it.editor != null && !it.hasLine && !editing.isOpen(it) }
    if (addable.isEmpty() && !editing.isAdding) return
    val colors = OctavoTheme.colors
    MeasuredBox(modifier) { width ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.DropdownList, onClick = editing::startAdding)
                    .heightIn(min = LineHeight),
        ) {
            GlyphIcon(Glyph.Add, null, tint = colors.subtle)
            Text("Add", style = OctavoTheme.type.body, color = colors.subtle)
        }
        MenuPanel(editing.isAdding, editing::stopAdding) {
            val chosen = editing.chosenIn(facts)
            if (chosen != null) {
                chosen.editor?.body?.invoke(editing::stopAdding, Modifier.width(width))
            } else {
                addable.forEach { fact ->
                    MenuRow(Modifier.clickable(role = Role.Button) { editing.choose(fact) }) {
                        GlyphIcon(fact.glyph, null, tint = colors.subtle)
                        Text(fact.name, style = OctavoTheme.type.label)
                    }
                }
            }
        }
    }
}

private val LineHeight = 35.dp
