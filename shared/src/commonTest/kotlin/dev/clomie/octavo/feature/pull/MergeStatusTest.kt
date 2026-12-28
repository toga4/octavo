package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 応答の形は、GitHub の実際の応答に合わせている */
class MergeStatusTest {
    /** ルールセットの番号ごとの、`current_user_can_bypass`。無い番号は 404 にする */
    private val bypasses = mutableMapOf<Int, String>()
    private val readRulesets = mutableListOf<Int>()

    @Test
    fun allowsWhenGitHubAllows() =
        runTest {
            for (state in listOf("CLEAN", "UNSTABLE", "HAS_HOOKS")) {
                assertEquals(emptyList(), blockers(MergeAnswer(state)), state)
            }
        }

    /** 知らない状態を、マージできると見せない */
    @Test
    fun blocksEveryOtherState() =
        runTest {
            for (state in listOf("BLOCKED", "BEHIND", "DIRTY", "UNKNOWN", "DRAFT", "NEW_STATE")) {
                assertFalse(status(MergeAnswer(state)).isAllowed, state)
            }
        }

    @Test
    fun explainsStatesWithoutRules() =
        runTest {
            assertEquals(listOf(MergeBlocker.Checking), blockers(MergeAnswer("UNKNOWN")))
            assertEquals(listOf(MergeBlocker.Conflict), blockers(MergeAnswer("DIRTY")))
            assertEquals(listOf(MergeBlocker.Behind), blockers(MergeAnswer("BEHIND")))
            assertEquals(listOf(MergeBlocker.Unexplained), blockers(MergeAnswer("BLOCKED")))
            assertEquals(listOf(MergeBlocker.Queued), blockers(MergeAnswer("BLOCKED", isInQueue = true)))
        }

    @Test
    fun listsEveryReasonFromRuleset() =
        runTest {
            val pull =
                load(
                    MergeAnswer(
                        "BLOCKED",
                        approvalCount = 1,
                        unresolvedCount = 2,
                        rules =
                            listOf(
                                reviewRule(approvals = 2, requiresResolution = true),
                                checkRule("lint", "test", "build"),
                                rule("DELETION", parameters = null),
                            ),
                    ),
                    reviewDecision = "REVIEW_REQUIRED",
                    checks =
                        nodes(
                            checkRun("lint", "FAILURE", isRequired = true),
                            checkRun("test", null, isRequired = true),
                            checkRun("screens", "FAILURE"),
                            checkRun("scan", "CANCELLED", isRequired = true),
                        ),
                )

            assertEquals(
                listOf(
                    MergeBlocker.FailedChecks(listOf("lint", "scan")),
                    // build は、まだ始まっていない
                    MergeBlocker.WaitingChecks(listOf("test", "build")),
                    MergeBlocker.Approvals(given = 1, required = 2),
                    MergeBlocker.Conversations(PartialCount(2)),
                ),
                pull.merge?.blockers,
            )
        }

    @Test
    fun ignoresUnresolvedThreadsUnlessRuleNeedsResolution() =
        runTest {
            val answer = MergeAnswer("BLOCKED", unresolvedCount = 2, rules = listOf(reviewRule(approvals = 1)))

            assertEquals(
                listOf(MergeBlocker.Approvals(given = 0, required = 1)),
                blockers(answer, reviewDecision = "REVIEW_REQUIRED"),
            )
        }

    @Test
    fun explainsRequestedChanges() =
        runTest {
            val answer = MergeAnswer("BLOCKED", approvalCount = 1, rules = listOf(reviewRule(approvals = 1)))

            assertEquals(
                listOf(MergeBlocker.ChangesRequested),
                blockers(answer, reviewDecision = "CHANGES_REQUESTED"),
            )
        }

    @Test
    fun marksBaseWhenRuleForbidsUpdate() =
        runTest {
            val frozen = MergeAnswer("BLOCKED", rules = listOf(rule("UPDATE")))

            val pull = load(frozen)
            assertEquals(listOf(MergeBlocker.FrozenBase(listOf("ruleset 1"))), pull.merge?.blockers)
            assertTrue(pull.isBaseFrozen)

            // Draft には、マージのボタンの代わりに Ready のボタンを出すが、base の印は付ける
            val draft = load(frozen, isDraft = true)
            assertNull(draft.merge)
            assertTrue(draft.isBaseFrozen)
            assertFalse(load(frozen, state = "MERGED").isBaseFrozen)
            // 見ている人に掛からないルールなら、GitHub はマージできると答える
            assertFalse(load(MergeAnswer("CLEAN", rules = listOf(rule("UPDATE")))).isBaseFrozen)
        }

    @Test
    fun namesRulesetsOfUnfamiliarRules() =
        runTest {
            val rules = listOf(rule("REQUIRED_SIGNATURES", ruleset = 1), rule("DELETION", ruleset = 2))

            assertEquals(
                listOf(MergeBlocker.OtherRules(listOf("ruleset 1"))),
                blockers(MergeAnswer("BLOCKED", rules = rules)),
            )
        }

    /** 方法が合わないときは、GitHub は `CLEAN` と答えるのに、マージすると失敗する */
    @Test
    fun blocksWhenNoMethodIsAllowed() =
        runTest {
            val linear = listOf(rule("REQUIRED_LINEAR_HISTORY", parameters = null))

            assertEquals(
                listOf(MergeBlocker.OtherRules(listOf("ruleset 1"))),
                blockers(MergeAnswer("CLEAN", methods = setOf("MERGE"), rules = linear)),
            )
            assertEquals(
                emptyList(),
                blockers(MergeAnswer("CLEAN", methods = setOf("MERGE", "SQUASH"), rules = linear)),
            )
        }

    @Test
    fun choosesMethodThatEveryRuleAllows() =
        runTest {
            val all = setOf("MERGE", "SQUASH", "REBASE")

            suspend fun method(
                preferred: String,
                vararg rules: String,
            ) = status(MergeAnswer(methods = all, preferredMethod = preferred, rules = rules.toList())).method

            assertEquals(MergeMethod.Squash, method("SQUASH"))
            assertEquals(
                MergeMethod.Rebase,
                method("SQUASH", reviewRule(0, methods = """"REBASE", "MERGE""""), linear()),
            )
            assertEquals(MergeMethod.Merge, method("SQUASH", reviewRule(0, methods = """"REBASE", "MERGE"""")))
        }

    /** リポジトリの設定とルールの両方が許す方法だけを、選べるようにする */
    @Test
    fun offersMethodsThatEveryRuleAllows() =
        runTest {
            val all = setOf("REBASE", "SQUASH", "MERGE")

            assertEquals(MergeMethod.entries, status(MergeAnswer(methods = all)).methods)
            assertEquals(
                listOf(MergeMethod.Squash, MergeMethod.Rebase),
                status(MergeAnswer(methods = all, rules = listOf(linear()))).methods,
            )
            assertEquals(listOf(MergeMethod.Merge), status(MergeAnswer(methods = setOf("MERGE"))).methods)
        }

    /** 予約できない PR では見せないが、ほかの人が予約していれば、取り消せなくても見せる */
    @Test
    fun readsAutoMerge() =
        runTest {
            suspend fun autoMerge(
                allows: Boolean = true,
                canChange: Boolean = true,
                method: String? = null,
            ) = status(
                MergeAnswer(
                    "BLOCKED",
                    allowsAutoMerge = allows,
                    canChangeAutoMerge = canChange,
                    autoMergeMethod = method,
                ),
            ).autoMerge

            assertEquals(AutoMerge(isOn = false), autoMerge())
            assertNull(autoMerge(allows = false))
            assertNull(autoMerge(canChange = false))
            assertEquals(AutoMerge(isOn = true, method = MergeMethod.Squash), autoMerge(method = "SQUASH"))
            assertEquals(
                AutoMerge(isOn = true, canChange = false, MergeMethod.Merge),
                autoMerge(canChange = false, method = "MERGE"),
            )
        }

    /** merge queue を使うブランチでは、方法が合わなくても queue に入れられる */
    @Test
    fun leavesMethodToQueue() =
        runTest {
            val status = status(MergeAnswer("CLEAN", usesQueue = true, rules = listOf(linear())))

            assertTrue(status.isAllowed)
            assertNull(status.method)
            assertEquals(emptyList(), status.methods)
        }

    @Test
    fun hidesButtonWithoutWritePermission() =
        runTest {
            for (permission in listOf("READ", "TRIAGE", null)) {
                assertNull(load(MergeAnswer(permission = permission)).merge, permission)
            }
            for (permission in listOf("WRITE", "MAINTAIN", "ADMIN")) {
                assertNotNull(load(MergeAnswer(permission = permission)).merge, permission)
            }
            assertNull(load(MergeAnswer(), state = "CLOSED").merge)
        }

    @Test
    fun bypassesOnlyWhenEveryBlockingRuleAllowsIt() =
        runTest {
            val review = reviewRule(approvals = 1, ruleset = 1)
            val checks = checkRule("lint", ruleset = 2)
            bypasses[1] = "always"
            bypasses[2] = "never"

            suspend fun canBypass(lint: String?) =
                status(
                    MergeAnswer("BLOCKED", rules = listOf(review, checks)),
                    reviewDecision = "REVIEW_REQUIRED",
                    checks = nodes(checkRun("lint", lint, isRequired = true)),
                ).canBypass

            // 満たしているルールは、bypass できなくてもかまわない
            assertTrue(canBypass(lint = "SUCCESS"))
            assertEquals(listOf(1), readRulesets)
            assertFalse(canBypass(lint = "FAILURE"))
            assertFalse(canBypass(lint = null))
        }

    @Test
    fun neverBypassesWhenUnsure() =
        runTest {
            val review = listOf(reviewRule(approvals = 1))

            suspend fun canBypass(answer: MergeAnswer) = status(answer, reviewDecision = "REVIEW_REQUIRED").canBypass

            // ルールセットを読めない
            assertFalse(canBypass(MergeAnswer("BLOCKED", rules = review)))
            // GitHub が一時的に答えられなくても、概要は見せる
            bypasses[1] = "unavailable"
            assertFalse(canBypass(MergeAnswer("BLOCKED", rules = review)))
            // GitHub が、知らない値を返した
            bypasses[1] = "sometimes"
            assertFalse(canBypass(MergeAnswer("BLOCKED", rules = review)))
            // どの条件が止めているか分からない
            assertFalse(status(MergeAnswer("BLOCKED")).canBypass)
        }

    /** コンフリクトは、管理者でも bypass できない */
    @Test
    fun neverBypassesWhatIsNotRule() =
        runTest {
            for (answer in listOf(
                MergeAnswer("DIRTY", canMergeAsAdmin = true),
                MergeAnswer("UNKNOWN", canMergeAsAdmin = true),
                MergeAnswer("BLOCKED", canMergeAsAdmin = true, isInQueue = true),
                MergeAnswer("CLEAN", canMergeAsAdmin = true),
            )) {
                assertFalse(status(answer).canBypass, answer.state)
            }
        }

    @Test
    fun trustsGitHubWhenAdminCanMerge() =
        runTest {
            val answer = MergeAnswer("BLOCKED", canMergeAsAdmin = true, rules = listOf(reviewRule(approvals = 1)))

            assertTrue(status(answer, reviewDecision = "REVIEW_REQUIRED").canBypass)
            assertEquals(emptyList(), readRulesets)
        }

    /** 管理者に強制しない保護では、`refUpdateRule` に条件が出ない */
    @Test
    fun explainsProtectionThatAdminCanBypass() =
        runTest {
            fun answer(isAdminEnforced: Boolean) =
                MergeAnswer(
                    "BLOCKED",
                    unresolvedCount = 1,
                    protection =
                        """{"pattern": "main", "isAdminEnforced": $isAdminEnforced, "requiredApprovingReviewCount": 1,
                        "requiredStatusCheckContexts": ["build"], "requiresConversationResolution": true, "lockBranch": true}""",
                    updateRule =
                        """{"pattern": "main", "requiredApprovingReviewCount": 0, "requiredStatusCheckContexts": []}""",
                )

            val status = status(answer(isAdminEnforced = false), reviewDecision = "REVIEW_REQUIRED")
            assertEquals(
                listOf(
                    MergeBlocker.WaitingChecks(listOf("build")),
                    MergeBlocker.Approvals(given = 0, required = 1),
                    MergeBlocker.Conversations(PartialCount(1)),
                    MergeBlocker.FrozenBase(listOf("branch protection (main)")),
                ),
                status.blockers,
            )
            assertTrue(status.canBypass)
            assertFalse(status(answer(isAdminEnforced = true), reviewDecision = "REVIEW_REQUIRED").canBypass)
        }

    /** 管理者でなければ、元の設定は読めない */
    @Test
    fun explainsProtectionToOthers() =
        runTest {
            val answer =
                MergeAnswer(
                    "BLOCKED",
                    permission = "WRITE",
                    updateRule =
                        """{"pattern": "main", "requiredApprovingReviewCount": 1, "requiredStatusCheckContexts": ["build"],
                        "viewerCanPush": true}""",
                )
            val status = status(answer, reviewDecision = "REVIEW_REQUIRED")

            assertEquals(
                listOf(
                    MergeBlocker.WaitingChecks(listOf("build")),
                    MergeBlocker.Approvals(given = 0, required = 1),
                ),
                status.blockers,
            )
            assertFalse(status.canBypass)
        }

    private fun linear() = rule("REQUIRED_LINEAR_HISTORY", ruleset = 9, parameters = null)

    private suspend fun blockers(
        answer: MergeAnswer,
        reviewDecision: String? = null,
    ) = status(answer, reviewDecision).blockers

    private suspend fun status(
        answer: MergeAnswer,
        reviewDecision: String? = null,
        checks: String = nodes(),
    ) = checkNotNull(load(answer, reviewDecision, checks).merge)

    private suspend fun load(
        answer: MergeAnswer,
        reviewDecision: String? = null,
        checks: String = nodes(),
        state: String = "OPEN",
        isDraft: Boolean = false,
    ): Pull {
        val (gitHub) =
            fakeRestGitHub { request, _ ->
                val path = request.url.encodedPath
                if (path == "/graphql") {
                    respond(pullResponse(state, isDraft, reviewDecision, checks, merge = answer))
                } else if (path.endsWith("/artifacts")) {
                    respond("[]")
                } else {
                    val id = path.removePrefix("/repos/toga4/octavo/rulesets/").toInt()
                    readRulesets += id
                    val bypass = bypasses[id]
                    if (bypass == "unavailable") return@fakeRestGitHub status(HttpStatusCode.BadGateway, "Bad Gateway")
                    bypass?.let { respond("""{"id": $id, "current_user_can_bypass": "$it"}""") }
                        ?: status(HttpStatusCode.NotFound, "Not Found")
                }
            }
        return PullApi(gitHub).load(PullRequestRef("toga4", "octavo", 42))
    }
}
