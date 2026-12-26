package dev.clomie.octavo.core.actions

import kotlinx.serialization.Serializable

/** リンクが指す、実行の一覧を絞る条件。付いていない条件は null */
@Serializable
data class RunQuery(
    /** `ci.yaml` のような、ワークフローのファイルの名前 */
    val workflow: String? = null,
    val state: RunState? = null,
    val branch: String? = null,
    val event: RunEvent? = null,
    /** 実行した人か bot のログイン名 */
    val actor: String? = null,
)
