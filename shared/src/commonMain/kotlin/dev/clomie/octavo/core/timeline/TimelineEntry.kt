package dev.clomie.octavo.core.timeline

import kotlin.time.Instant

/** タイムラインの 1 項目。[T] は、PR では会話、Issue ではコメントである */
sealed interface TimelineEntry<out T> {
    data class Happened(
        val activity: Activity,
    ) : TimelineEntry<Nothing>

    data class Said<T>(
        val post: T,
    ) : TimelineEntry<T>
}

/**
 * 出来事 [activities] の間に、新しい順に並んだ文 [posts] を、書き始めた日時で挟み、新しい順に並べる。
 *
 * [activities] は GitHub が返した順を保つ。
 * コミットの日時は、PR に加わった日時より前のことがあり、日時で並べ直すと、force push などとの前後が入れ替わる。
 * 文を添えたレビューは、出来事と会話の両方に同じ ID で入っているため、会話だけを見せる。
 */
fun <T> timelineOf(
    activities: List<Activity>,
    posts: List<T>,
    idOf: (T) -> String,
    startOf: (T) -> Instant,
): List<TimelineEntry<T>> {
    val ids = posts.mapTo(mutableSetOf(), idOf)
    // 同じ日時の文は、渡された順を保つ
    val waiting = ArrayDeque(posts.asReversed().sortedBy(startOf))
    val entries = mutableListOf<TimelineEntry<T>>()
    for (activity in activities) {
        if (activity.id in ids) continue
        while (waiting.isNotEmpty() && startOf(waiting.first()) < activity.at) {
            entries += TimelineEntry.Said(waiting.removeFirst())
        }
        val joined = (entries.lastOrNull() as? TimelineEntry.Happened)?.activity?.joinedWith(activity)
        if (joined != null) entries.removeLast()
        entries += TimelineEntry.Happened(joined ?: activity)
    }
    entries += waiting.map { TimelineEntry.Said(it) }
    return entries.asReversed()
}
