package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.waitUntilExactlyOneExists

/**
 * 待つのをあきらめるまでの時間。
 *
 * 既定の 1 秒では、CI が混んでいるときに、画面を初めて開くテストが落ちる。条件を満たせばすぐに進むため、長くてもテストは遅くならない。
 */
private const val TIMEOUT_MILLIS = 30_000L

/** [matcher] に合う部品が、1 つだけ出るまで待つ */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.waitForOne(matcher: SemanticsMatcher) =
    waitUntilExactlyOneExists(timeoutMillis = TIMEOUT_MILLIS, matcher = matcher)

@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.waitForCondition(condition: () -> Boolean) =
    waitUntil(timeoutMillis = TIMEOUT_MILLIS, condition = condition)
