package com.example.widget

import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.MedicationWithSchedules
import com.example.util.DateTimeFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class WidgetDoseSnapshotTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun sampleMed(
        id: Long = 1L,
        name: String = "Morning Med",
        doseAmount: Double = 10.0,
        maxDoseAmount: Double? = 20.0,
        doseUnit: String = "mg",
        strengthPerUnit: Double? = 10.0,
        allowHalfSteps: Boolean = true
    ) = MedicationEntity(
        id = id,
        name = name,
        doseAmount = doseAmount,
        maxDoseAmount = maxDoseAmount,
        doseUnit = doseUnit,
        strengthPerUnit = strengthPerUnit,
        allowHalfSteps = allowHalfSteps,
        supplyUnitLabel = "tablets",
        remainingSupply = 30.0
    )

    @Test
    fun `inline dose stepper steps by half tablet strength and enforces bounds`() {
        val med = sampleMed(doseAmount = 10.0, maxDoseAmount = 20.0, strengthPerUnit = 10.0, allowHalfSteps = true)
        assertEquals(5.0, WidgetDoseMath.stepSizeFor(med), 0.001)
        assertEquals(15.0, WidgetDoseMath.stepUp(med, 10.0), 0.001)
        assertEquals(5.0, WidgetDoseMath.stepDown(med, 10.0), 0.001)
        assertEquals(5.0, WidgetDoseMath.stepDown(med, 5.0), 0.001)
        assertEquals("½ tab", WidgetDoseMath.formatCompactDose(0.5, "tablets"))
        assertEquals("15 mg", WidgetDoseMath.formatCompactDose(15.0, "mg"))
    }

    @Test
    fun `snapshot picks next upcoming dose and prioritizes unchecked taken doses for checkin`() {
        val todayIso = "2026-11-29"
        val nowMillis = DateTimeFormatters.epochMillisForIsoDateAndTime(todayIso, 13, 50, utc)

        val med = sampleMed(id = 1L, name = "Adderall IR", doseAmount = 10.0)
        val morningSched = MedicationScheduleEntity(id = 10L, medicationId = 1L, hour = 8, minute = 0)
        val noonSched = MedicationScheduleEntity(id = 11L, medicationId = 1L, hour = 12, minute = 0)
        val afternoonSched = MedicationScheduleEntity(id = 12L, medicationId = 1L, hour = 14, minute = 0)

        val checkedInMorningLog = IntakeLogEntity(
            id = 100L,
            medicationId = 1L,
            scheduleId = 10L,
            scheduledDate = todayIso,
            scheduledHour = 8,
            scheduledMinute = 0,
            actualTimestampMillis = DateTimeFormatters.epochMillisForIsoDateAndTime(todayIso, 8, 5, utc),
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = 10.0,
            doseUnitSnapshot = "mg",
            feelTagsCsv = "Focused"
        )
        val uncheckedNoonLog = IntakeLogEntity(
            id = 101L,
            medicationId = 1L,
            scheduleId = 11L,
            scheduledDate = todayIso,
            scheduledHour = 12,
            scheduledMinute = 0,
            actualTimestampMillis = DateTimeFormatters.epochMillisForIsoDateAndTime(todayIso, 12, 10, utc),
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = 15.0,
            doseUnitSnapshot = "mg"
        )

        val snapshot = WidgetSnapshotBuilder.build(
            medications = listOf(MedicationWithSchedules(med, listOf(morningSched, noonSched, afternoonSched))),
            todayLogs = listOf(checkedInMorningLog, uncheckedNoonLog),
            nowMillis = nowMillis,
            timeZone = utc,
            pendingAmountForSchedule = { id -> if (id == 12L) 15.0 else null }
        )

        assertTrue(snapshot.hasMedications)
        assertEquals(2, snapshot.todayTakenCount)
        assertEquals(3, snapshot.todayScheduledCount)

        val next = snapshot.nextUpcoming
        assertNotNull(next)
        assertEquals(12L, next!!.schedule.id)
        assertEquals(15.0, next.plannedAmount, 0.001)
        assertTrue(next.isModifiedFromDefault)
        assertTrue(next.isDueNow) // 13:50 is within 15 min of 14:00

        assertEquals(2, snapshot.previousDosesToday.size)
        // Unchecked noon dose must appear first so compact 4x2 mode offers immediate 1-tap Check-in
        assertEquals(101L, snapshot.previousDosesToday[0].log.id)
        assertFalse(snapshot.previousDosesToday[0].hasCheckIn)
        assertEquals(100L, snapshot.previousDosesToday[1].log.id)
        assertTrue(snapshot.previousDosesToday[1].hasCheckIn)
        assertEquals(1, snapshot.previousDosesToday[1].tagCount)
    }

    @Test
    fun `snapshot shows tomorrow preview when all today doses are logged`() {
        val todayIso = "2026-11-29"
        val nowMillis = DateTimeFormatters.epochMillisForIsoDateAndTime(todayIso, 21, 0, utc)
        val med = sampleMed(id = 2L, name = "Lisinopril", doseAmount = 10.0)
        val sched = MedicationScheduleEntity(id = 20L, medicationId = 2L, hour = 8, minute = 0)
        val log = IntakeLogEntity(
            id = 200L,
            medicationId = 2L,
            scheduleId = 20L,
            scheduledDate = todayIso,
            scheduledHour = 8,
            scheduledMinute = 0,
            actualTimestampMillis = DateTimeFormatters.epochMillisForIsoDateAndTime(todayIso, 8, 10, utc),
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = 10.0,
            doseUnitSnapshot = "mg"
        )

        val snapshot = WidgetSnapshotBuilder.build(
            medications = listOf(MedicationWithSchedules(med, listOf(sched))),
            todayLogs = listOf(log),
            nowMillis = nowMillis,
            timeZone = utc
        )

        assertNull(snapshot.nextUpcoming)
        assertNotNull(snapshot.tomorrowFirstDoseLabel)
        assertTrue(snapshot.tomorrowFirstDoseLabel!!.contains("Lisinopril"))
        assertTrue(snapshot.tomorrowFirstDoseLabel!!.contains("Tomorrow"))
    }
}
