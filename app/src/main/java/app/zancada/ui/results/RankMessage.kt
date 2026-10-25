package app.zancada.ui.results

/** What a workout did to the profile's place in this week's ranking, when it is worth saying. */
sealed interface RankMessage {
    /** The profile was not ranked this week before the workout. */
    data class Position(val rank: Int) : RankMessage

    data class Climb(val rank: Int) : RankMessage
}

/** Null when the place is the same, lower, or lost: the results never point down. */
fun rankMessage(before: Int?, after: Int?): RankMessage? = when {
    after == null -> null
    before == null -> RankMessage.Position(after)
    after < before -> RankMessage.Climb(after)
    else -> null
}
