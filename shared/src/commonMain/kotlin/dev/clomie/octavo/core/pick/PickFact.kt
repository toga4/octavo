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
 * 担当者やラベルのように、題名の下に並べ、一覧から選ぶ属性。
 *
 * 値があれば [PickFactLines] が 1 行で並べる。まだ無ければ行を並べず、[AddFactLine] から選ぶ。
 * 値の無い行で、本文が下へ押し出されないようにするためである。
 * 親の Issue のように、押すと開く行を別に並べるものは、値があっても [hasLine] を false にし、[AddFactLine] から変える。
 */
class PickFact<T : Choice>(
    val glyph: Glyph,
    val name: String,
    /** 1 行に並べる値がある */
    val hasLine: Boolean,
    /** 変えられないときは null */
    val pick: Pick<T>?,
    /** 一覧の項目の描き方 */
    val item: @Composable RowScope.(T) -> Unit,
    /** 検索欄に薄く見せる文 */
    val hint: String = "Find by name",
    /** アイコンの色。null なら、ほかの行と同じにする */
    val tint: Color? = null,
    /** 値だけでは何の行か分からない */
    val showsName: Boolean = false,
    /** [content] に並べるものの間 */
    val gap: Dp = 11.dp,
    val content: @Composable FlowRowScope.() -> Unit = {},
)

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

    internal fun choose(fact: PickFact<*>) {
        name = fact.name
    }

    /** 閉じる動きの間も同じ一覧を見せるため、[name] は次に開くまで残す */
    internal fun close() {
        isOpen = false
    }

    internal fun chosenIn(facts: List<PickFact<*>>): PickFact<*>? = facts.find { it.name == name }

    /** 選んでいる途中の [fact]。行を増やすと、開いている一覧が動くため、選び終えるまで並べない */
    internal fun holds(fact: PickFact<*>): Boolean = isOpen && fact.name == name
}

@Composable
fun rememberFactAdding(): FactAdding = remember { FactAdding() }

/** 並べる行か、足せる属性がある */
fun List<PickFact<*>>.isNotBlank(): Boolean = any { it.hasLine || it.pick != null }

/** [facts] のうち、並べる値のあるものを並べる */
@Composable
fun PickFactLines(
    facts: List<PickFact<*>>,
    adding: FactAdding,
) = facts.filter { it.hasLine && !adding.holds(it) }.forEach { PickFactLine(it) }

/**
 * 左端にアイコンを置き、その右で値を折り返す行。
 *
 * 変えられるときは右端に印を置く。行のどこを押しても、行の下に、行と同じ幅の一覧を開く。
 */
@Composable
private fun <T : Choice> PickFactLine(
    fact: PickFact<T>,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    val pick = fact.pick
    val press = if (pick == null) Modifier else Modifier.clickable(role = Role.DropdownList) { isOpen = true }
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
            if (pick != null) PickMark(pick, "Choose ${fact.name.lowercase()}")
        }
        if (pick != null) {
            PickMenu(isOpen, pick, fact.hint, width, onClose = { isOpen = false }, item = fact.item)
        }
    }
}

/** いくつでも選べるものには「+」を、1 つだけを選ぶものには、選ぶメニューと同じ印を付ける */
@Composable
private fun PickMark(
    pick: Pick<*>,
    description: String,
) {
    if (pick.isSingle) {
        MenuMark(Modifier.semantics { contentDescription = description })
    } else {
        GlyphIcon(Glyph.Add, description, size = 14.dp)
    }
}

/** [facts] のうち、行を並べていないものを選ぶ行。押すと属性の一覧を開き、続けて、選んだ属性の候補を同じ所に開く */
@Composable
fun AddFactLine(
    facts: List<PickFact<*>>,
    adding: FactAdding,
    modifier: Modifier = Modifier,
) {
    val addable = facts.filter { it.pick != null && !it.hasLine }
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
                FactChoices(chosen, adding::close, Modifier.width(width))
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

@Composable
private fun <T : Choice> FactChoices(
    fact: PickFact<T>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    fact.pick?.let { PickList(it, fact.hint, fact.item, onClose, modifier) }
}

private val LineHeight = 35.dp
