package com.example.domain

import com.example.data.model.IntakeLogEntity

data class DoubleDoseGuardResult(
    val requiresWarning: Boolean,
    val elapsedMillis: Long,
    val remainingCooldownMillis: Long
)

/**
 * Pure domain evaluator for the Double-Dose Safety Guard.
 * Operates strictly on UTC epoch millisecond deltas so DST shifts and timezone travel
 * can never prematurely clear or falsely extend the safety cooldown.
 */
class DoubleDoseGuard {

    fun evaluate(
        lastTakenLog: IntakeLogEntity?,
        guardMinutes: Int,
        nowUtcMillis: Long = System.currentTimeMillis(),
        targetScheduleId: Long? = null,
        targetScheduledDateIso: String? = null
    ): DoubleDoseGuardResult {
        if (lastTakenLog == null || guardMinutes <= 0) {
            return DoubleDoseGuardResult(
                requiresWarning = false,
                elapsedMillis = Long.MAX_VALUE,
                remainingCooldownMillis = 0L
            )
        }

        // Editing/updating the exact same already-logged slot is not a second dose.
        val isSameExistingSlot = targetScheduleId != null &&
            targetScheduledDateIso != null &&
            lastTakenLog.scheduleId == targetScheduleId &&
            lastTakenLog.scheduledDate == targetScheduledDateIso
        if (isSameExistingSlot) {
            return DoubleDoseGuardResult(
                requiresWarning = false,
                elapsedMillis = (nowUtcMillis - lastTakenLog.actualTimestampMillis).coerceAtLeast(0L),
                remainingCooldownMillis = 0L
            )
        }

        return evaluateTimestamp(
            lastTakenUtcMillis = lastTakenLog.actualTimestampMillis,
            guardMinutes = guardMinutes,
            nowUtcMillis = nowUtcMillis
        )
    }

    fun evaluateTimestamp(
        lastTakenUtcMillis: Long?,
        guardMinutes: Int,
        nowUtcMillis: Long = System.currentTimeMillis()
    ): DoubleDoseGuardResult {
        if (lastTakenUtcMillis == null || guardMinutes <= 0) {
            return DoubleDoseGuardResult(
                requiresWarning = false,
                elapsedMillis = Long.MAX_VALUE,
                remainingCooldownMillis = 0L
            )
        }
        val windowMillis = guardMinutes * 60_000L
        val elapsedMillis = nowUtcMillis - lastTakenUtcMillis
        val withinWindow = elapsedMillis in 0L until windowMillis
        return DoubleDoseGuardResult(
            requiresWarning = withinWindow,
            elapsedMillis = elapsedMillis.coerceAtLeast(0L),
            remainingCooldownMillis = if (withinWindow) windowMillis - elapsedMillis else 0L
        )
    }
}
