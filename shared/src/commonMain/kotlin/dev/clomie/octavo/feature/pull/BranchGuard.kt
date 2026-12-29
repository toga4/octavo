package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.code.BRANCH_PREFIX
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** マージの方法 */
enum class MergeMethod {
    Merge,
    Squash,
    Rebase,
    ;

    companion object {
        /** GraphQL の表記から探す。知らない方法は null にする */
        internal fun of(name: String): MergeMethod? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

/**
 * base のブランチに掛かる条件のまとまり。ルールセットは 1 つずつ、従来の branch protection は全体で 1 つにする。
 *
 * 2 つの仕組みの条件を同じ形にそろえ、マージできない理由を同じ方法で探す。
 */
internal data class BranchGuard(
    val source: Source,
    val requiredApprovals: Int = 0,
    /** 承認の数のほかに、コードオーナーなど、だれが承認するかも決めている */
    val limitsApprovers: Boolean = false,
    val requiresResolution: Boolean = false,
    val requiredChecks: Set<String> = emptySet(),
    val requiresWorkflows: Boolean = false,
    /** base の最新の変更を取り込んでいることを求める */
    val requiresLatestBase: Boolean = false,
    val forbidsUpdate: Boolean = false,
    val allowedMethods: Set<MergeMethod> = MergeMethod.entries.toSet(),
    /** 個別の見せ方が無い種類の条件がある */
    val hasOtherRules: Boolean = false,
) {
    val limitsMethods: Boolean get() = allowedMethods.size < MergeMethod.entries.size

    sealed interface Source {
        val name: String

        data class Ruleset(
            override val name: String,
            /** 読めないルールセットでは null */
            val id: Int?,
        ) : Source

        data class Protection(
            override val name: String,
            val canBypass: Boolean,
        ) : Source
    }
}

/** [branch] に掛かる条件。読めなくても概要は使えるため、読めた分だけを返す */
internal suspend fun GitHubClient.readBase(
    ref: PullRequestRef,
    branch: String,
): BaseRefNode? =
    graphql<BaseData>(BASE_QUERY) {
        put("owner", ref.owner)
        put("repo", ref.repo)
        put("branch", BRANCH_PREFIX + branch)
    }.readable.repository.ref

private const val BASE_QUERY = $$"""
    query($owner: String!, $repo: String!, $branch: String!) {
      repository(owner: $owner, name: $repo) { ref(qualifiedName: $branch) { $${BaseRefNode.FIELDS} } }
    }
"""

@Serializable
private class BaseData(
    val repository: BaseRepository,
)

@Serializable
private class BaseRepository(
    val ref: BaseRefNode? = null,
)

/** GraphQL の `baseRef` から、ブランチに掛かる条件を読む形。問い合わせには [FIELDS] を使う */
@Serializable
internal class BaseRefNode(
    private val rules: Nodes<RuleNode>? = null,
    private val branchProtectionRule: ProtectionNode? = null,
    private val refUpdateRule: ProtectionNode? = null,
) {
    /** [isAdmin] は、見ている人がリポジトリの管理者かどうか */
    fun guards(isAdmin: Boolean): List<BranchGuard> {
        // refUpdateRule は、見ている人に掛かる条件だけを返す。管理者に強制しない条件も見せるために、管理者には元の設定を使う
        val protection = branchProtectionRule ?: refUpdateRule
        return rules
            // 1 ページに収まらないほど多いルールを読まなくても、マージできるかは GitHub の判定で決める
            ?.firstPage()
            .orEmpty()
            .groupBy { it.repositoryRuleset?.databaseId }
            .map { (_, rules) -> rules.toGuard() } + listOfNotNull(protection?.toGuard(isAdmin))
    }

    companion object {
        /** 読めなくても、概要の残りを見せる項目 */
        val OPTIONAL_FIELDS = setOf("rules", "branchProtectionRule", "refUpdateRule", "repositoryRuleset")

        private const val PROTECTION_FIELDS =
            "pattern requiredApprovingReviewCount requiredStatusCheckContexts " +
                "requiresCodeOwnerReviews requiresConversationResolution requiresLinearHistory"

        const val FIELDS =
            "rules(first: 100) { ${Nodes.PAGE_INFO} nodes { type repositoryRuleset { databaseId name } parameters { " +
                "... on PullRequestParameters { requiredApprovingReviewCount requireCodeOwnerReview " +
                "requireLastPushApproval requiredReviewers { minimumApprovals } " +
                "requiredReviewThreadResolution allowedMergeMethods } " +
                "... on RequiredStatusChecksParameters { strictRequiredStatusChecksPolicy " +
                "requiredStatusChecks { context } } } } } " +
                "branchProtectionRule { $PROTECTION_FIELDS isAdminEnforced requireLastPushApproval lockBranch " +
                "requiresStrictStatusChecks requiresCommitSignatures requiresDeployments restrictsPushes } " +
                "refUpdateRule { $PROTECTION_FIELDS requiresSignatures viewerCanPush }"
    }
}

/** ルールセットのルール 1 つ */
@Serializable
internal class RuleNode(
    val type: String,
    val repositoryRuleset: RulesetNode? = null,
    val parameters: Parameters? = null,
) {
    @Serializable
    class RulesetNode(
        val databaseId: Int? = null,
        val name: String,
    )

    /** ルールの種類ごとの項目を、まとめて受け取る形 */
    @Serializable
    class Parameters(
        val requiredApprovingReviewCount: Int = 0,
        val requireCodeOwnerReview: Boolean = false,
        val requireLastPushApproval: Boolean = false,
        val requiredReviewers: List<RequiredReviewer>? = null,
        val requiredReviewThreadResolution: Boolean = false,
        val allowedMergeMethods: List<String>? = null,
        val strictRequiredStatusChecksPolicy: Boolean = false,
        val requiredStatusChecks: List<RequiredCheck> = emptyList(),
    ) {
        val limitsApprovers: Boolean
            get() = requireCodeOwnerReview || requireLastPushApproval || !requiredReviewers.isNullOrEmpty()
    }

    @Serializable
    class RequiredReviewer(
        val minimumApprovals: Int? = null,
    )

    @Serializable
    class RequiredCheck(
        val context: String,
    )
}

private fun List<RuleNode>.toGuard(): BranchGuard {
    val ruleset = first().repositoryRuleset
    val types = map { it.type }.toSet()
    val parameters = mapNotNull { it.parameters }
    return BranchGuard(
        source = BranchGuard.Source.Ruleset(ruleset?.name ?: "Ruleset", ruleset?.databaseId),
        requiredApprovals = parameters.maxOfOrNull { it.requiredApprovingReviewCount } ?: 0,
        limitsApprovers = parameters.any { it.limitsApprovers },
        requiresResolution =
            "REQUIRED_REVIEW_THREAD_RESOLUTION" in types || parameters.any { it.requiredReviewThreadResolution },
        requiredChecks = parameters.flatMap { it.requiredStatusChecks }.map { it.context }.toSet(),
        requiresWorkflows = "WORKFLOWS" in types,
        requiresLatestBase = parameters.any { it.strictRequiredStatusChecksPolicy },
        forbidsUpdate = types.any { it in UpdateRules },
        allowedMethods =
            parameters
                .mapNotNull { it.allowedMergeMethods }
                .map { names -> names.mapNotNull(MergeMethod::of).toSet() }
                .fold(methodsFor(isLinear = "REQUIRED_LINEAR_HISTORY" in types), Set<MergeMethod>::intersect),
        hasOtherRules = types.any { it !in UpdateRules && it !in KnownRules },
    )
}

/** 従来の branch protection。`BranchProtectionRule` と `RefUpdateRule` の両方を受け取る */
@Serializable
internal class ProtectionNode(
    private val pattern: String,
    private val requiredApprovingReviewCount: Int? = null,
    private val requiredStatusCheckContexts: List<String?>? = null,
    private val requiresCodeOwnerReviews: Boolean = false,
    private val requiresConversationResolution: Boolean = false,
    private val requiresLinearHistory: Boolean = false,
    // ここから下は BranchProtectionRule だけが持つ
    private val isAdminEnforced: Boolean = true,
    private val requireLastPushApproval: Boolean = false,
    private val lockBranch: Boolean = false,
    private val requiresStrictStatusChecks: Boolean = false,
    private val requiresCommitSignatures: Boolean = false,
    private val requiresDeployments: Boolean = false,
    private val restrictsPushes: Boolean = false,
    // ここから下は RefUpdateRule だけが持つ
    private val requiresSignatures: Boolean = false,
    private val viewerCanPush: Boolean = true,
) {
    private val hasOtherRules: Boolean
        get() =
            requiresCommitSignatures || requiresDeployments || restrictsPushes || requiresSignatures || !viewerCanPush

    fun toGuard(isAdmin: Boolean) =
        BranchGuard(
            source = BranchGuard.Source.Protection("branch protection ($pattern)", isAdmin && !isAdminEnforced),
            requiredApprovals = requiredApprovingReviewCount ?: 0,
            limitsApprovers = requiresCodeOwnerReviews || requireLastPushApproval,
            requiresResolution = requiresConversationResolution,
            requiredChecks = requiredStatusCheckContexts.orEmpty().filterNotNull().toSet(),
            requiresLatestBase = requiresStrictStatusChecks,
            forbidsUpdate = lockBranch,
            allowedMethods = methodsFor(requiresLinearHistory),
            hasOtherRules = hasOtherRules,
        )
}

/** 履歴を一直線に保つブランチには、マージコミットを作れない */
private fun methodsFor(isLinear: Boolean): Set<MergeMethod> =
    MergeMethod.entries.toSet() - if (isLinear) setOf(MergeMethod.Merge) else emptySet()

private val UpdateRules = setOf("UPDATE", "LOCK_BRANCH")

/** 個別の見せ方があるルールと、マージを止めないルール */
private val KnownRules =
    setOf(
        "PULL_REQUEST",
        "REQUIRED_STATUS_CHECKS",
        "REQUIRED_REVIEW_THREAD_RESOLUTION",
        "REQUIRED_LINEAR_HISTORY",
        "WORKFLOWS",
        "MERGE_QUEUE",
        "CREATION",
        "DELETION",
        "NON_FAST_FORWARD",
        "COPILOT_CODE_REVIEW",
    )
