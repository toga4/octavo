package dev.clomie.octavo.core.listing

/** 一覧を並べる順。何で比べるかと、その向きを、別々に選ぶ */
data class Order<T : OrderBasis>(
    val basis: T,
    val direction: Direction = Direction.Descending,
)

/** 並べるときに比べるもの。一覧ごとに、選べるものを enum に並べる */
interface OrderBasis {
    val label: String

    /** 時刻を比べる。数を比べるときとは、向きの呼び方が違う */
    val isTime: Boolean
}

enum class Direction(
    internal val key: String,
) {
    /** 新しいものか、多いものから */
    Descending("desc"),

    /** 古いものか、少ないものから */
    Ascending("asc"),
    ;

    internal fun labelFor(basis: OrderBasis): String =
        when (this) {
            Descending -> if (basis.isTime) "Newest" else "Most"
            Ascending -> if (basis.isTime) "Oldest" else "Fewest"
        }
}
