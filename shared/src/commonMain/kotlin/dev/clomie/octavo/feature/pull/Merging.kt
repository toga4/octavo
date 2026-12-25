package dev.clomie.octavo.feature.pull

/**
 * マージのボタンを押した後の表示と、鍵の状態。
 *
 * 鍵は、開いて見せた理由だけを bypass するためのものである。
 * 理由が変わるか、確かめる表示を閉じると、閉じた状態に戻す。
 */
data class Merging(
    val step: Step = Step.Idle,
    val isUnlocked: Boolean = false,
    /** 利用者が選び直した方法。選んでいなければ null */
    val chosenMethod: MergeMethod? = null,
) {
    enum class Step {
        Idle,

        /** できない理由を、吹き出しで見せている */
        Explaining,

        /** マージするかを確かめている */
        Confirming,
    }

    fun canMerge(status: MergeStatus): Boolean = status.isAllowed || bypasses(status)

    /** ルールを bypass してマージすることになる */
    fun bypasses(status: MergeStatus): Boolean = isUnlocked && status.canBypass && !status.isAllowed

    /** マージするか予約するときに使う方法。merge queue が決めるときは null */
    fun methodFor(status: MergeStatus): MergeMethod? = chosenMethod?.takeIf { it in status.methods } ?: status.method

    internal fun press(status: MergeStatus): Merging =
        when {
            canMerge(status) -> copy(step = Step.Confirming)
            step == Step.Explaining -> Merging()
            else -> Merging(Step.Explaining)
        }

    internal fun toggleLock() = Merging(isUnlocked = !isUnlocked)

    /** 読み直した [after] に合わせる。確かめている間に push かルールの変更があれば、見ていないものをマージしないように、確かめ直す */
    internal fun follow(
        before: Pull?,
        after: Pull,
    ): Merging {
        val status = after.merge
        val isSame = before?.headCommit == after.headCommit && before.merge == status
        return when {
            isSame -> this
            status == null || status.isAllowed || step == Step.Idle -> Merging()
            else -> Merging(Step.Explaining, chosenMethod = chosenMethod)
        }
    }
}
