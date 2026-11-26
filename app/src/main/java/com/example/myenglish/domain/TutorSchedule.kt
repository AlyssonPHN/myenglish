package com.example.myenglish.domain

import java.time.Instant
import java.time.ZoneId

object TutorSchedule {

    /** start == end means "always active"; start > end spans midnight (e.g. 22 → 6). */
    fun isWithinActiveHours(hour: Int, startHour: Int, endHour: Int): Boolean = when {
        startHour == endHour -> true
        startHour < endHour -> hour in startHour until endHour
        else -> hour >= startHour || hour < endHour
    }

    fun shouldSendQuestion(
        now: Long,
        lastActivityAt: Long,
        intervalMinutes: Int,
        startHour: Int,
        endHour: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val hour = Instant.ofEpochMilli(now).atZone(zone).hour
        if (!isWithinActiveHours(hour, startHour, endHour)) return false
        return now - lastActivityAt >= intervalMinutes * 60_000L
    }
}
