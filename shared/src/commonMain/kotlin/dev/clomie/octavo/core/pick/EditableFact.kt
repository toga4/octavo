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
    content: @Composable FlowRowScope.() -> Unit = {},
): EditableFact {
    val editor =
        pick?.let {
            FactEditor(it.isSingle) { onClose, modifier -> PickList(it, hint, item, onClose, modifier) }
        }
    return EditableFact(glyph, name, hasLine, editor, tint, showsName, gap, content)
}

/** [AddFactLine] で選んでいる属性 */
@Stable
class FactAdding {
    internal var isOpen by mutableStateOf(false)
        private set
    private var name by mutableStateOf<String?>(null)

    internal fun open() {
        name = null
        isOpen = true
    }

    internal fun choose(fact: EditableFact) {
        name = fact.name
    }

    /** 閉じる動きの間も同じ一覧を見せるため、[name] は次に開くまで残す */
    internal fun close() {
        isOpen = false
    }

    internal fun chosenIn(facts: List<EditableFact>): EditableFact? = facts.find { it.name == name }

    /** 選んでいる途中の [fact]。行を増やすと、開いている一覧が動くため、選び終えるまで並べない */
    internal fun holds(fact: EditableFact): Boolean = isOpen && fact.name == name
}

@Composable
fun rememberFactAdding(): FactAdding = remember { FactAdding() }

/** 並べる行か、足せる属性がある */
fun List<EditableFact>.isNotBlank(): Boolean = any { it.hasLine || it.editor != null }

/** [facts] のうち、並べる値のあるものを並べる */
@Composable
fun EditableFactLines(
    facts: List<EditableFact>,
    adding: FactAdding,
) = facts.filter { it.hasLine && !adding.holds(it) }.forEach { EditableFactLine(it) }

/**
 * 左端にアイコンを置き、その右で値を折り返す行。
 *
 * 変えられるときは右端に印を置く。行のどこを押しても、行の下に、行と同じ幅の一覧を開く。
 */
@Composable
private fun EditableFactLine(
    fact: EditableFact,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    val editor = fact.editor
    val press = if (editor == null) Modifier else Modifier.clickable(role = Role.DropdownList) { isOpen = true }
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
            val onClose = { isOpen = false }
            MenuPanel(isOpen, onClose) { editor.body(onClose, Modifier.width(width)) }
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
    adding: FactAdding,
    modifier: Modifier = Modifier,
) {
    val addable = facts.filter { it.editor != null && !it.hasLine }
    if (addable.isEmpty() && !adding.isOpen) return
    val colors = OctavoTheme.colors
    MeasuredBox(modifier) { width ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.DropdownList, onClick = adding::open)
                    .heightIn(min = LineHeight),
        ) {
            GlyphIcon(Glyph.Add, null, tint = colors.subtle)
            Text("Add", style = OctavoTheme.type.body, color = colors.subtle)
        }
        MenuPanel(adding.isOpen, adding::close) {
            val chosen = adding.chosenIn(facts)
            if (chosen != null) {
                chosen.editor?.body?.invoke(adding::close, Modifier.width(width))
            } else {
                addable.forEach { fact ->
                    MenuRow(Modifier.clickable(role = Role.Button) { adding.choose(fact) }) {
                        GlyphIcon(fact.glyph, null, tint = colors.subtle)
                        Text(fact.name, style = OctavoTheme.type.label)
                    }
                }
            }
        }
    }
}

private val LineHeight = 35.dp
