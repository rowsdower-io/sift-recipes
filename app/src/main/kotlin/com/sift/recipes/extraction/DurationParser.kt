package com.sift.recipes.extraction

object DurationParser {
    private val isoDurationRegex = Regex(
        pattern = """^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""",
        option = RegexOption.IGNORE_CASE,
    )

    private val humanDurationRegex = Regex(
        pattern = """(\d+(?:\.\d+)?)\s*(days?|d|hours?|hrs?|hr|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)\b""",
        option = RegexOption.IGNORE_CASE,
    )

    fun parseToMinutes(raw: String?): Int? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null

        val isoMatch = isoDurationRegex.matchEntire(text)
        if (isoMatch != null) {
            val days = isoMatch.groupValues[1].toIntOrNull() ?: 0
            val hours = isoMatch.groupValues[2].toIntOrNull() ?: 0
            val minutes = isoMatch.groupValues[3].toIntOrNull() ?: 0
            val seconds = isoMatch.groupValues[4].toIntOrNull() ?: 0

            val baseMinutes = days * 24 * 60 + hours * 60 + minutes
            val totalMinutes = when {
                baseMinutes == 0 && seconds in 1..59 -> 1
                seconds > 0 -> baseMinutes + (seconds + 30) / 60
                else -> baseMinutes
            }
            return totalMinutes.takeIf { it > 0 }
        }

        val matches = humanDurationRegex.findAll(text).toList()
        if (matches.isNotEmpty()) {
            var totalSeconds = 0.0
            for (match in matches) {
                val amount = match.groupValues[1].toDoubleOrNull() ?: continue
                when (match.groupValues[2].lowercase()) {
                    "d", "day", "days" -> totalSeconds += amount * 86_400.0
                    "h", "hr", "hrs", "hour", "hours" -> totalSeconds += amount * 3_600.0
                    "m", "min", "mins", "minute", "minutes" -> totalSeconds += amount * 60.0
                    "s", "sec", "secs", "second", "seconds" -> totalSeconds += amount
                }
            }
            if (totalSeconds <= 0.0) return null
            val roundedMinutes = kotlin.math.round(totalSeconds / 60.0).toInt()
            return if (roundedMinutes == 0 && totalSeconds >= 1.0) 1 else roundedMinutes.takeIf { it > 0 }
        }

        return null
    }

    fun formatMinutes(minutes: Int?): String? {
        if (minutes == null || minutes <= 0) return null
        val hours = minutes / 60
        val mins = minutes % 60
        return when {
            hours > 0 && mins > 0 -> "$hours hr $mins min"
            hours > 0 -> "$hours hr"
            else -> "$mins min"
        }
    }
}
