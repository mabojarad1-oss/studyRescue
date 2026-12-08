package com.studyrescue.app

import com.studyrescue.app.data.*
import org.junit.Assert.*
import org.junit.Test

class SchedulerTest {
    private val needs = listOf(Need(1, 5, 3, 3))

    @Test fun fits() {
        val r = schedule(needs, 0) { 2 }
        assertEquals(5, r.slots.sumOf { it.hours })
        assertTrue(r.shortage.isEmpty())
    }

    @Test fun missedDayCausesShortage() {
        val r = schedule(needs, 0) { if (it == 0L) 0 else 2 }
        assertEquals(1, r.shortage[1L])
        assertTrue(r.slots.none { it.day == 0L || it.day >= 3L })
    }

    @Test fun nearestExamFirst() {
        val r = schedule(listOf(Need(1, 2, 9, 1), Need(2, 2, 1, 1)), 0) { 2 }
        assertEquals(2L, r.slots.first().chapterId)
    }
}
