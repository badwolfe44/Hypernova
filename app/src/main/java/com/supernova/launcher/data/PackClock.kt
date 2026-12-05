package com.supernova.launcher.data

// A live clock icon an icon pack declares (#82): its appfilter's
// <dynamic-clock> entry names a drawable - a layer list, or an adaptive icon
// whose foreground is one - and which of its layers are the hour, minute and
// second hands. Each hand is a rotating layer turned by its level; the
// drawable as shipped shows the default time, so the levels are counted
// from that. A layer index of -1 is a hand the clock doesn't have.
data class PackClock(
    val drawable: String,
    val hourLayer: Int = NO_LAYER,
    val minuteLayer: Int = NO_LAYER,
    val secondLayer: Int = NO_LAYER,
    val defaultHour: Int = 0,
    val defaultMinute: Int = 0,
    val defaultSecond: Int = 0
) {

    // The hour hand: twelve hours of sixty steps, so it creeps on with
    // the minutes. `hour` is 0..23.
    fun hourLevel(hour: Int, minute: Int): Int =
        Math.floorMod(hour - defaultHour, HOURS) * MINUTES + minute

    // The minute hand: the hour's minutes, carried on past the hour.
    fun minuteLevel(hour: Int, minute: Int): Int =
        Math.floorMod(hour, HOURS) * MINUTES + Math.floorMod(minute - defaultMinute, MINUTES)

    // The second hand, ten steps a second.
    fun secondLevel(second: Int): Int =
        Math.floorMod(second - defaultSecond, MINUTES) * SECOND_STEPS

    companion object {
        const val NO_LAYER = -1
        private const val HOURS = 12
        private const val MINUTES = 60
        private const val SECOND_STEPS = 10

        // An entry from its attributes, by name; null when it names no
        // drawable or no hand.
        fun parse(attribute: (String) -> String?): PackClock? {
            val drawable = attribute("drawable")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            fun number(name: String, default: Int) = attribute(name)?.trim()?.toIntOrNull() ?: default
            val clock = PackClock(
                drawable = drawable,
                hourLayer = number("hourLayerIndex", NO_LAYER),
                minuteLayer = number("minuteLayerIndex", NO_LAYER),
                secondLayer = number("secondLayerIndex", NO_LAYER),
                defaultHour = number("defaultHour", 0),
                defaultMinute = number("defaultMinute", 0),
                defaultSecond = number("defaultSecond", 0)
            )
            val hands = listOf(clock.hourLayer, clock.minuteLayer, clock.secondLayer)
            return clock.takeIf { hands.any { it >= 0 } }
        }

        // The minute a clock icon is drawn for, as its cache key carries it:
        // 0..1439 through the day.
        fun minuteOfDay(hour: Int, minute: Int): Int = hour * MINUTES + minute
    }
}
