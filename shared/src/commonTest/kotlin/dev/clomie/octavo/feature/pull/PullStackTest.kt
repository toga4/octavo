package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 応答の形と、下書きでも `CLEAN` になることは、GitHub の実際の応答で確かめた */
class PullStackTest {
    private val sent = mutableListOf<String>()

    /** マージした PR は、一緒にマージする PR に数えない */
    @Test
    fun readsStack() =
        runTest {
            val pull = load(stackEntry(1, isMerged = true), stackEntry(2), stackEntry(3), stackEntry(4), position = 3)

            val stack = pull.stack!!
            assertEquals(listOf(41, 42, 43, 44), stack.pulls.map { it.pull.ref.number })
            assertEquals(listOf(42), stack.downstack.map { it.pull.ref.number })
            assertEquals("main", pull.mergeBase)
            assertTrue(pull.merge!!.isAllowed)
        }

    @Test
    fun waitsForDownstack() =
        runTest {
            fun Pull.blockers() =
                merge!!.blockers.map { blocker ->
                    if (blocker is MergeBlocker.Downstack) blocker.pulls.map { it.ref.number } else blocker
                }

            assertEquals(listOf(listOf(41)), load(stackEntry(1, isDraft = true), stackEntry(2)).blockers())
            assertEquals(listOf(listOf(41)), load(stackEntry(1, "BLOCKED"), stackEntry(2)).blockers())
            assertEquals(listOf(MergeBlocker.Checking), load(stackEntry(1, "UNKNOWN"), stackEntry(2)).blockers())
            // 上にある PR は、一緒にマージしない
            assertEquals(emptyList(), load(stackEntry(1), stackEntry(2), stackEntry(3, "BLOCKED")).blockers())
        }

    /** ルールは、すぐ下の PR のブランチではなく、一番下の PR のマージ先から読む。下に PR があれば、bypass できない */
    @Test
    fun readsRulesOfStackBase() =
        runTest {
            val blocked = MergeAnswer("BLOCKED", canMergeAsAdmin = true)
            val upper = load(stackEntry(1), stackEntry(2), merge = blocked)

            assertEquals(listOf(MergeBlocker.Approvals(0, 2)), upper.merge!!.blockers)
            assertFalse(upper.merge.canBypass)
            assertContains(sent.last(), "refs/heads/main")

            sent.clear()
            val bottom = load(stackEntry(1), stackEntry(2), merge = blocked, position = 1, base = "main")
            assertEquals(listOf(MergeBlocker.Unexplained), bottom.merge!!.blockers)
            assertEquals(1, sent.size)
        }

    /** 上にある PR からの予約は見せるだけにし、下に PR があれば、予約させない */
    @Test
    fun limitsAutoMerge() =
        runTest {
            val entries = arrayOf(stackEntry(1), stackEntry(2))

            assertNull(load(*entries, merge = MergeAnswer("BLOCKED", allowsAutoMerge = true)).merge!!.autoMerge)
            assertEquals(
                AutoMerge(isOn = true, canChange = false, MergeMethod.Squash),
                load(*entries, merge = MergeAnswer(stackAutoMergeMethod = "SQUASH")).merge!!.autoMerge,
            )
        }

    private suspend fun load(
        vararg entries: String,
        position: Int = 2,
        merge: MergeAnswer = MergeAnswer(),
        base: String = "stack-1",
    ): Pull {
        val gitHub =
            fakeGitHub { body ->
                when {
                    "ref(qualifiedName" in body -> {
                        sent += body
                        """{"data": {"repository": {"ref": {"rules": ${nodes(reviewRule(approvals = 2))}}}}}"""
                    }

                    "lastCommit" in body -> {
                        pullResponse()
                    }

                    "mergeStateStatus" in body -> {
                        sent += body
                        pullResponse(
                            reviewDecision = "REVIEW_REQUIRED".takeIf { merge.state == "BLOCKED" && base != "main" },
                            base = base,
                            merge = merge,
                            stack = stack(*entries),
                            position = position,
                        )
                    }

                    else -> {
                        """{"data": {}}"""
                    }
                }
            }
        return PullApi(gitHub).load(PullRequestRef("toga4", "octavo", 40 + position))
    }
}
