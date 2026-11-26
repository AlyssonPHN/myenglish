package com.example.myenglish.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class TutorScheduleTest {
    private val zone = ZoneOffset.UTC
    private fun at(hour: Int) = ZonedDateTime.of(2026, 11, 6, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun `active hours within the same day`() {
        assertTrue(TutorSchedule.isWithinActiveHours(8, 8, 22))
        assertFalse(TutorSchedule.isWithinActiveHours(22, 8, 22))
        assertFalse(TutorSchedule.isWithinActiveHours(3, 8, 22))
    }

    @Test fun `active hours spanning midnight`() {
        assertTrue(TutorSchedule.isWithinActiveHours(23, 22, 6))
        assertTrue(TutorSchedule.isWithinActiveHours(2, 22, 6))
        assertFalse(TutorSchedule.isWithinActiveHours(12, 22, 6))
    }

    @Test fun `equal start and end means always active`() {
        assertTrue(TutorSchedule.isWithinActiveHours(3, 0, 0))
    }

    @Test fun `sends only after interval and inside active hours`() {
        val now = at(10)
        assertTrue(TutorSchedule.shouldSendQuestion(now, now - 60 * 60_000L, 60, 8, 22, zone))
        assertFalse(TutorSchedule.shouldSendQuestion(now, now - 30 * 60_000L, 60, 8, 22, zone))
        assertFalse(TutorSchedule.shouldSendQuestion(at(23), 0, 60, 8, 22, zone))
    }
}
