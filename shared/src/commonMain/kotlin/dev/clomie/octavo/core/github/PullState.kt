package dev.clomie.octavo.core.github

/** PR の状態 */
enum class PullState {
    Draft,
    Open,
    Merged,
    Closed,
    ;

    companion object {
        /** GraphQL の [state] と [isDraft] が表す状態。閉じた PR も Draft のままのことがある */
        fun of(
            state: String,
            isDraft: Boolean,
        ): PullState =
            when {
                state == "MERGED" -> Merged
                state == "CLOSED" -> Closed
                isDraft -> Draft
                else -> Open
            }
    }
}
