package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performScrollToNode

/**
 * 待つのをあきらめるまでの時間。
 *
 * 既定の 1 秒では、CI が混んでいるときに、画面を初めて開くテストが落ちる。条件を満たせばすぐに進むため、長くてもテストは遅くならない。
 */
private const val TIMEOUT_MILLIS = 30_000L

/** [matcher] に合う部品が、1 つだけ出るまで待つ */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.waitForOne(matcher: SemanticsMatcher) =
    waitForCondition("${matcher.description} に合う部品が 1 つだけある") {
        onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).size == 1
    }

/** [matcher] に合う部品が、すべて消えるまで待つ */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.waitForNone(matcher: SemanticsMatcher) =
    waitForCondition("${matcher.description} に合う部品が無い") {
        onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
    }

/**
 * 縦に送る一覧を、[matcher] に合う項目まで送る。
 *
 * 一覧の後ろの項目は、初めの項目が出た後に届くことがある。届いていなければ、届くまで待つ。
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.scrollToOne(matcher: SemanticsMatcher) =
    waitForCondition("${matcher.description} に合う項目が、縦に送る一覧にある") {
        try {
            onNode(isVerticalList()).performScrollToNode(matcher)
            true
        } catch (_: AssertionError) {
            false
        }
    }

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.waitForCondition(
    description: String? = null,
    condition: () -> Boolean,
) = waitUntil(
    timeoutMillis = TIMEOUT_MILLIS,
    conditionDescription = description,
    condition = {
        passMainTime()
        condition()
    },
)

/**
 * `Dispatchers.Main` の時計を少し進める。
 *
 * Robolectric の時計は、進めないと止まっている。
 * 入力が止まるのを待つ処理などの `delay` は、時計を進めないと、いつまでも終わらない。
 */
internal expect fun passMainTime()
