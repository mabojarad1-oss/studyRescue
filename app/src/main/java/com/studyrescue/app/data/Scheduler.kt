package com.studyrescue.app.data

data class Need(val chapterId: Long, val hours: Int, val examDay: Long, val difficulty: Int)
data class Slot(val chapterId: Long, val day: Long, val hours: Int)
data class Result(val slots: List<Slot>, val shortage: Map<Long, Int>)

/** Nearest exam first; spreads chapters to about 2 hours each per day. */
fun schedule(needs: List<Need>, today: Long, capacity: (Long) -> Int): Result {
    val left = needs.associate { it.chapterId to it.hours.coerceAtLeast(0) }.toMutableMap()
    val slots = mutableListOf<Slot>()
    var day = today
    val end = needs.maxOfOrNull { it.examDay } ?: today
    while (day < end) {
        val used = mutableMapOf<Long, Int>()
        for (hour in 0 until capacity(day)) {
            val next = needs.filter { it.examDay > day && left.getValue(it.chapterId) > 0 }
                .minWithOrNull(compareBy<Need>({ it.examDay }, { (used[it.chapterId] ?: 0) / 2 }, { -it.difficulty }))
                ?: break
            used[next.chapterId] = (used[next.chapterId] ?: 0) + 1
            left[next.chapterId] = left.getValue(next.chapterId) - 1
        }
        used.forEach { (id, h) -> slots.add(Slot(id, day, h)) }
        day++
    }
    return Result(slots, left.filterValues { it > 0 })
}
