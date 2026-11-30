package com.example

import com.example.data.local.UserPreferences
import com.example.data.model.AppColorPalette
import com.example.data.model.BuiltInConditions
import com.example.data.model.HeadingStyle
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationForm
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationScheduleEntity
import com.example.data.model.MedicationWithSchedules
import com.example.data.model.ThemeMode
import com.example.data.repository.FullDataSnapshot
import com.example.domain.DoubleDoseGuard
import com.example.domain.RefillForecastEngine
import com.example.domain.YesterdayCatchUpEvaluator
import com.example.export.BackupManager
import com.example.notifications.ReminderScheduler
import com.example.util.DateTimeFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.Random
import java.util.TimeZone

class SageDoseReliabilityUnitTest {

    private val refillEngine = RefillForecastEngine()
    private val doubleDoseGuard = DoubleDoseGuard()
    private val catchUpEvaluator = YesterdayCatchUpEvaluator()

    @Test
    fun `DST spring forward preserves wall-clock reminder hour and calendar day counts`() {
        val laTz = TimeZone.getTimeZone("America/Los_Angeles")
        // 2026-03-07 22:00 PST (night before Spring Forward on 2026-03-08 02:00 -> 03:00 PDT)
        val nightBefore = Calendar.getInstance(laTz).apply {
            set(2026, Calendar.MARCH, 7, 22, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val expectedBase8amPdt = Calendar.getInstance(laTz).apply {
            set(2026, Calendar.MARCH, 8, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val jitterMinutes = 15
        val rng = Random(1234L)
        repeat(40) {
            val trigger = ReminderScheduler.computeNextRandomizedTriggerMillis(
                hour = 8,
                minute = 0,
                jitterMinutes = jitterMinutes,
                forceTomorrow = true,
                nowMillis = nightBefore,
                random = rng,
                timeZone = laTz
            )
            val diffMillis = trigger - expectedBase8amPdt
            assertTrue(
                "Trigger across Spring Forward must stay within ±15m of 8:00 AM PDT (diff=${diffMillis / 1000}s)",
                diffMillis in -(jitterMinutes * 60_000L)..(jitterMinutes * 60_000L)
            )
            // Verify local offset at trigger time is PDT (-07:00 = -25200s)
            assertEquals(-25200, DateTimeFormatters.localZoneOffsetSeconds(trigger, laTz))
        }

        // Calendar days between 2026-03-07 and 2026-03-08 must be exactly 1 despite 23-hour day
        assertEquals(1, DateTimeFormatters.daysBetweenIsoDates("2026-03-07", "2026-03-08"))
        assertEquals(7, DateTimeFormatters.daysBetweenIsoDates("2026-03-05", "2026-03-12"))

        // Yesterday Catch-Up after Spring Forward at 03:10 PDT on 2026-03-08 resolves yesterday as 2026-03-07
        val morningAfterDst = Calendar.getInstance(laTz).apply {
            set(2026, Calendar.MARCH, 8, 3, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val createdEarlier = Calendar.getInstance(laTz).apply {
            set(2026, Calendar.MARCH, 1, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val med = MedicationEntity(
            id = 1L,
            name = "Advair",
            form = MedicationForm.INHALER,
            doseAmount = 1.0,
            doseUnit = "puffs",
            createdAtMillis = createdEarlier
        )
        val sched = MedicationScheduleEntity(id = 10L, medicationId = 1L, hour = 8, minute = 0)
        val catchUp = catchUpEvaluator.evaluate(
            medications = listOf(MedicationWithSchedules(med, listOf(sched))),
            allLogs = emptyList(),
            nowMillis = morningAfterDst,
            timeZone = laTz
        )
        assertEquals("2026-03-08", catchUp.todayIsoDate)
        assertEquals("2026-03-07", catchUp.yesterdayIsoDate)
        assertEquals(1, catchUp.unloggedSlots.size)
        assertEquals(10L, catchUp.unloggedSlots.first().schedule.id)
    }

    @Test
    fun `DST fall back preserves wall-clock reminder and UTC double-dose guard delta`() {
        val laTz = TimeZone.getTimeZone("America/Los_Angeles")
        // 2026-10-31 22:00 PDT (night before Fall Back on 2026-11-01 02:00 -> 01:00 PST)
        val nightBefore = Calendar.getInstance(laTz).apply {
            set(2026, Calendar.OCTOBER, 31, 22, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val expectedBase8amPst = Calendar.getInstance(laTz).apply {
            set(2026, Calendar.NOVEMBER, 1, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val trigger = ReminderScheduler.computeNextRandomizedTriggerMillis(
            hour = 8,
            minute = 0,
            jitterMinutes = 10,
            forceTomorrow = true,
            nowMillis = nightBefore,
            random = Random(99L),
            timeZone = laTz
        )
        val diffMillis = trigger - expectedBase8amPst
        assertTrue(diffMillis in -(10 * 60_000L)..(10 * 60_000L))
        // Local offset at trigger time is PST (-08:00 = -28800s)
        assertEquals(-28800, DateTimeFormatters.localZoneOffsetSeconds(trigger, laTz))
        assertEquals(1, DateTimeFormatters.daysBetweenIsoDates("2026-11-01", "2026-11-02"))

        // Double-Dose Safety Guard across the repeated 1:30 AM Fall Back hour:
        // First 1:30 AM PDT = 2026-11-01T08:30:00Z; second 1:30 AM PST = 2026-11-01T09:30:00Z (60m elapsed UTC)
        val first130PdtUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.NOVEMBER, 1, 8, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val second130PstUtc = first130PdtUtc + 60 * 60_000L

        val priorLog = IntakeLogEntity(
            id = 1L,
            medicationId = 2L,
            scheduleId = 20L,
            scheduledDate = "2026-11-01",
            scheduledHour = 1,
            scheduledMinute = 30,
            actualTimestampMillis = first130PdtUtc,
            localZoneOffsetSeconds = DateTimeFormatters.localZoneOffsetSeconds(first130PdtUtc, laTz),
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = 10.0,
            doseUnitSnapshot = "mg"
        )
        assertEquals(-25200, priorLog.localZoneOffsetSeconds) // PDT -07:00

        val guardResult = doubleDoseGuard.evaluate(
            lastTakenLog = priorLog,
            guardMinutes = 180,
            nowUtcMillis = second130PstUtc,
            targetScheduleId = 21L,
            targetScheduledDateIso = "2026-11-01"
        )
        assertTrue(guardResult.requiresWarning)
        assertEquals(60 * 60_000L, guardResult.elapsedMillis)
        assertEquals(120 * 60_000L, guardResult.remainingCooldownMillis)
    }

    @Test
    fun `timezone travel preserves UTC double-dose guard, zone offset formatting, and midnight catch-up`() {
        val nyTz = TimeZone.getTimeZone("America/New_York")
        val tokyoTz = TimeZone.getTimeZone("Asia/Tokyo")

        // 2026-01-15 10:00 EST = 2026-01-15 15:00 UTC = 2026-01-16 00:00 JST (already tomorrow in Tokyo!)
        val doseUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.JANUARY, 15, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nyOffset = DateTimeFormatters.localZoneOffsetSeconds(doseUtc, nyTz)
        val tokyoOffset = DateTimeFormatters.localZoneOffsetSeconds(doseUtc, tokyoTz)
        assertEquals(-18000, nyOffset)
        assertEquals(32400, tokyoOffset)
        assertEquals("UTC-05:00", DateTimeFormatters.formatZoneOffset(nyOffset))
        assertEquals("UTC+09:00", DateTimeFormatters.formatZoneOffset(tokyoOffset))

        val nyLog = IntakeLogEntity(
            id = 5L,
            medicationId = 3L,
            scheduleId = 30L,
            scheduledDate = DateTimeFormatters.todayIsoDate(doseUtc, nyTz),
            scheduledHour = 10,
            scheduledMinute = 0,
            actualTimestampMillis = doseUtc,
            localZoneOffsetSeconds = nyOffset,
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = 10.0,
            doseUnitSnapshot = "mg"
        )
        assertEquals("2026-01-15", nyLog.scheduledDate)

        // 90 minutes later (UTC), user switches device timezone to Asia/Tokyo -> guard (180m) MUST still trigger
        val ninetyMinLaterUtc = doseUtc + 90 * 60_000L
        val guardInTokyo = doubleDoseGuard.evaluate(
            lastTakenLog = nyLog,
            guardMinutes = 180,
            nowUtcMillis = ninetyMinLaterUtc,
            targetScheduleId = 31L,
            targetScheduledDateIso = DateTimeFormatters.todayIsoDate(ninetyMinLaterUtc, tokyoTz)
        )
        assertTrue(guardInTokyo.requiresWarning)
        assertEquals(90 * 60_000L, guardInTokyo.remainingCooldownMillis)

        // Editing the exact same slot is never flagged as a double-dose
        val sameSlotEdit = doubleDoseGuard.evaluate(
            lastTakenLog = nyLog,
            guardMinutes = 180,
            nowUtcMillis = ninetyMinLaterUtc,
            targetScheduleId = 30L,
            targetScheduledDateIso = "2026-01-15"
        )
        assertFalse(sameSlotEdit.requiresWarning)

        // Midnight rollover in Asia/Tokyo at 2026-01-16 01:30 JST:
        // Existing med created 3 days earlier with 1 logged slot + 1 unlogged slot on 2026-01-15;
        // Brand-new med created today (2026-01-16 JST) must NOT appear in Yesterday Catch-Up.
        val oldMed = MedicationEntity(
            id = 3L,
            name = "Controller Inhaler",
            form = MedicationForm.INHALER,
            doseAmount = 1.0,
            doseUnit = "puffs",
            createdAtMillis = doseUtc - 3 * 86_400_000L
        )
        val newMedCreatedTodayInTokyo = MedicationEntity(
            id = 4L,
            name = "Brand New Med",
            form = MedicationForm.TABLET,
            doseAmount = 10.0,
            doseUnit = "mg",
            createdAtMillis = ninetyMinLaterUtc
        )
        val schedMorning = MedicationScheduleEntity(id = 30L, medicationId = 3L, hour = 10, minute = 0)
        val schedEvening = MedicationScheduleEntity(id = 31L, medicationId = 3L, hour = 20, minute = 0)
        val newSched = MedicationScheduleEntity(id = 40L, medicationId = 4L, hour = 9, minute = 0)

        val catchUpInTokyo = catchUpEvaluator.evaluate(
            medications = listOf(
                MedicationWithSchedules(oldMed, listOf(schedMorning, schedEvening)),
                MedicationWithSchedules(newMedCreatedTodayInTokyo, listOf(newSched))
            ),
            allLogs = listOf(nyLog),
            nowMillis = ninetyMinLaterUtc,
            timeZone = tokyoTz
        )
        assertEquals("2026-01-16", catchUpInTokyo.todayIsoDate)
        assertEquals("2026-01-15", catchUpInTokyo.yesterdayIsoDate)
        assertEquals(1, catchUpInTokyo.unloggedSlots.size)
        assertEquals(31L, catchUpInTokyo.unloggedSlots.first().schedule.id)
    }

    @Test
    fun `refill forecast engine handles half-tablets, variable doses, and rescue inhaler puffs across DST`() {
        val laTz = TimeZone.getTimeZone("America/Los_Angeles")
        // 2026-03-10 12:00 PDT (2 days after Spring Forward on 2026-03-08)
        val nowMillis = Calendar.getInstance(laTz).apply {
            set(2026, Calendar.MARCH, 10, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 1. Variable half-tablet medication: 10-20 mg (10 mg/tablet, half-steps ON), 2 scheduled slots/day
        val variableMed = MedicationEntity(
            id = 10L,
            name = "Variable Tablet",
            form = MedicationForm.TABLET,
            doseAmount = 10.0,
            maxDoseAmount = 20.0,
            doseUnit = "mg",
            strengthPerUnit = 10.0,
            allowHalfSteps = true,
            remainingSupply = 25.0,
            supplyUnitLabel = "tablets"
        )
        // Log 4 days spanning Spring Forward (Mar 7, 8, 9, 10):
        // Day 0 (Mar 7): 5mg (0.5 tab) + 15mg (1.5 tabs) = 2.0 tabs
        // Day 1 (Mar 8): 10mg (1.0 tab) + 15mg (1.5 tabs) = 2.5 tabs
        // Day 2 (Mar 9): 5mg (0.5 tab) + 20mg (2.0 tabs) = 2.5 tabs
        // Day 3 (Mar 10): 15mg (1.5 tabs) + 15mg (1.5 tabs) = 3.0 tabs
        // Total = 10.0 tabs over 4 calendar days = 2.5 tabs/day typical; max prescribed = 4.0 tabs/day
        val dailyPairs = listOf(
            3 to (5.0 to 15.0),
            2 to (10.0 to 15.0),
            1 to (5.0 to 20.0),
            0 to (15.0 to 15.0)
        )
        val variableLogs = dailyPairs.flatMap { (daysAgo, pair) ->
            val iso = DateTimeFormatters.isoDateDaysAgo(daysAgo, nowMillis, laTz)
            listOf(
                IntakeLogEntity(
                    medicationId = 10L,
                    scheduleId = 100L,
                    scheduledDate = iso,
                    scheduledHour = 8,
                    scheduledMinute = 0,
                    actualTimestampMillis = nowMillis - daysAgo * 86_400_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = pair.first,
                    doseUnitSnapshot = "mg",
                    supplyDeductedSnapshot = pair.first / 10.0
                ),
                IntakeLogEntity(
                    medicationId = 10L,
                    scheduleId = 101L,
                    scheduledDate = iso,
                    scheduledHour = 14,
                    scheduledMinute = 0,
                    actualTimestampMillis = nowMillis - daysAgo * 86_400_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = pair.second,
                    doseUnitSnapshot = "mg",
                    supplyDeductedSnapshot = pair.second / 10.0
                )
            )
        }

        val varForecast = refillEngine.forecast(
            medication = variableMed,
            enabledScheduleCount = 2,
            medicationLogs = variableLogs,
            nowMillis = nowMillis,
            timeZone = laTz
        )
        assertTrue(varForecast.usingActualHistory)
        assertEquals(2.5, varForecast.typicalDailyBurn, 0.001)
        assertEquals(4.0, varForecast.maxDailyBurn, 0.001)
        assertEquals(10, varForecast.typicalDaysLeft) // 25 / 2.5 = 10 days
        assertEquals(6, varForecast.maxDoseDaysLeft)  // floor(25 / 4.0) = 6 days
        assertTrue(varForecast.hasDistinctMaxRange)

        // 2. Rescue inhaler (unscheduled PRN puffs only, scheduleId = null, enabledScheduleCount = 0)
        val rescueInhaler = MedicationEntity(
            id = 11L,
            name = "Albuterol HFA",
            form = MedicationForm.INHALER,
            doseAmount = 1.0,
            maxDoseAmount = 2.0,
            doseUnit = "puffs",
            supplyUnitsPerDose = 1.0,
            supplyUnitLabel = "puffs",
            isAsNeeded = true,
            remainingSupply = 60.0,
            conditionKeysCsv = BuiltInConditions.KEY_ASTHMA,
            medicationRole = MedicationRole.RESCUE
        )
        // 5 consecutive days of unscheduled rescue usage: 4 puffs/day (exceeds baseline 2 puffs/day)
        val rescueLogs = (0..4).flatMap { daysAgo ->
            val iso = DateTimeFormatters.isoDateDaysAgo(daysAgo, nowMillis, laTz)
            listOf(
                IntakeLogEntity(
                    medicationId = 11L,
                    scheduleId = null,
                    scheduledDate = iso,
                    scheduledHour = 9,
                    scheduledMinute = 15,
                    actualTimestampMillis = nowMillis - daysAgo * 86_400_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 2.0,
                    doseUnitSnapshot = "puffs",
                    supplyDeductedSnapshot = 2.0
                ),
                IntakeLogEntity(
                    medicationId = 11L,
                    scheduleId = null,
                    scheduledDate = iso,
                    scheduledHour = 17,
                    scheduledMinute = 45,
                    actualTimestampMillis = nowMillis - daysAgo * 86_400_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 2.0,
                    doseUnitSnapshot = "puffs",
                    supplyDeductedSnapshot = 2.0
                )
            )
        }
        val rescueForecast = refillEngine.forecast(
            medication = rescueInhaler,
            enabledScheduleCount = 0,
            medicationLogs = rescueLogs,
            nowMillis = nowMillis,
            timeZone = laTz
        )
        assertTrue(rescueForecast.usingActualHistory)
        assertEquals(4.0, rescueForecast.typicalDailyBurn, 0.001)
        assertEquals(4.0, rescueForecast.maxDailyBurn, 0.001) // maxDailyBurn never below actual typical burn
        assertEquals(15, rescueForecast.typicalDaysLeft)     // 60 / 4.0 = 15 days
        assertEquals(15, rescueForecast.maxDoseDaysLeft)
    }

    @Test
    fun `versioned JSON backup v4 round-trips zone offsets and preferences, reads v2-v3, and rejects future versions`() {
        val snapshot = FullDataSnapshot(
            medications = listOf(
                MedicationEntity(
                    id = 1L,
                    name = "Albuterol",
                    form = MedicationForm.INHALER,
                    doseAmount = 2.0,
                    doseUnit = "puffs",
                    supplyUnitLabel = "puffs",
                    conditionKeysCsv = BuiltInConditions.KEY_ASTHMA,
                    medicationRole = MedicationRole.RESCUE
                )
            ),
            schedules = listOf(MedicationScheduleEntity(id = 10L, medicationId = 1L, hour = 8, minute = 0)),
            intakeLogs = listOf(
                IntakeLogEntity(
                    id = 100L,
                    medicationId = 1L,
                    scheduleId = 10L,
                    scheduledDate = "2026-01-15",
                    scheduledHour = 8,
                    scheduledMinute = 0,
                    actualTimestampMillis = 1_768_482_000_000L,
                    localZoneOffsetSeconds = -18000, // UTC-05:00
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 2.0,
                    doseUnitSnapshot = "puffs",
                    supplyDeductedSnapshot = 2.0
                ),
                IntakeLogEntity(
                    id = 101L,
                    medicationId = 1L,
                    scheduleId = null,
                    scheduledDate = "2026-01-16",
                    scheduledHour = 14,
                    scheduledMinute = 30,
                    actualTimestampMillis = 1_768_541_400_000L,
                    localZoneOffsetSeconds = 32400, // UTC+09:00
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 2.0,
                    doseUnitSnapshot = "puffs",
                    supplyDeductedSnapshot = 2.0
                )
            ),
            dosageAdjustments = emptyList(),
            conditionProfiles = BuiltInConditions.defaults
        )
        val originalPrefs = UserPreferences(
            themeMode = ThemeMode.DARK,
            colorPalette = AppColorPalette.CUSTOM,
            useDynamicColor = false,
            amoledDark = true,
            headingStyle = HeadingStyle.MODERN,
            customPrimaryArgb = 0xFF1A6B5C.toInt(),
            customSecondaryArgb = 0xFF425E75.toInt(),
            customTertiaryArgb = 0xFFC76B3E.toInt(),
            soundUri = UserPreferences.SOUND_SILENT,
            soundTitle = "Silent (Vibrate Only)",
            refillAlertHour = 19,
            refillAlertMinute = 30,
            showExactRandomizedTime = true,
            stickyRemindersEnabled = false,
            repeatNudgeMinutes = 30,
            doubleDoseGuardMinutes = 240
        )

        val out = ByteArrayOutputStream()
        BackupManager.writeBackup(out, snapshot, originalPrefs)
        val jsonText = out.toString(Charsets.UTF_8.name())
        assertTrue(jsonText.contains("\"schemaVersion\": ${BackupManager.CURRENT_SCHEMA_VERSION}"))
        assertTrue(jsonText.contains("\"localZoneOffsetSeconds\": -18000"))
        assertTrue(jsonText.contains("\"localZoneOffsetSeconds\": 32400"))
        assertTrue(jsonText.contains("\"amoledDark\": true"))

        val parsedV4 = BackupManager.parseBackup(ByteArrayInputStream(out.toByteArray())).getOrThrow()
        assertEquals(2, parsedV4.intakeLogCount)
        assertEquals(-18000, parsedV4.snapshot.intakeLogs[0].localZoneOffsetSeconds)
        assertEquals(32400, parsedV4.snapshot.intakeLogs[1].localZoneOffsetSeconds)

        val restoredPrefs = parsedV4.restoredPreferences
        assertNotNull(restoredPrefs)
        assertEquals(ThemeMode.DARK, restoredPrefs!!.themeMode)
        assertEquals(AppColorPalette.CUSTOM, restoredPrefs.colorPalette)
        assertTrue(restoredPrefs.amoledDark)
        assertEquals(HeadingStyle.MODERN, restoredPrefs.headingStyle)
        assertEquals(0xFF1A6B5C.toInt(), restoredPrefs.customPrimaryArgb)
        assertEquals(0xFF425E75.toInt(), restoredPrefs.customSecondaryArgb)
        assertEquals(0xFFC76B3E.toInt(), restoredPrefs.customTertiaryArgb)
        assertEquals(UserPreferences.SOUND_SILENT, restoredPrefs.soundUri)
        assertEquals(19, restoredPrefs.refillAlertHour)
        assertEquals(30, restoredPrefs.refillAlertMinute)
        assertTrue(restoredPrefs.showExactRandomizedTime)
        assertFalse(restoredPrefs.stickyRemindersEnabled)
        assertEquals(30, restoredPrefs.repeatNudgeMinutes)
        assertEquals(240, restoredPrefs.doubleDoseGuardMinutes)

        // v2 JSON (without localZoneOffsetSeconds or preferences) restores cleanly with fallback offset
        val v2Json = """
            {
              "schemaVersion": 2,
              "exportedAtMillis": 1768482000000,
              "medications": [
                {
                  "id": 1,
                  "name": "Advair",
                  "form": "INHALER",
                  "doseAmount": 1.0,
                  "doseUnit": "puffs",
                  "conditionKeysCsv": "asthma",
                  "medicationRole": "CONTROLLER"
                }
              ],
              "schedules": [],
              "intakeLogs": [
                {
                  "id": 50,
                  "medicationId": 1,
                  "scheduledDate": "2026-01-15",
                  "scheduledHour": 8,
                  "scheduledMinute": 0,
                  "actualTimestampMillis": 1768482000000,
                  "status": "TAKEN",
                  "doseAmountSnapshot": 1.0,
                  "doseUnitSnapshot": "puffs",
                  "supplyDeductedSnapshot": 1.0,
                  "triggerTagsCsv": "Cold Air"
                }
              ],
              "dosageAdjustments": [],
              "conditionProfiles": []
            }
        """.trimIndent()
        val parsedV2 = BackupManager.parseBackup(ByteArrayInputStream(v2Json.toByteArray())).getOrThrow()
        assertEquals(1, parsedV2.intakeLogCount)
        assertNull(parsedV2.restoredPreferences)
        assertEquals(
            DateTimeFormatters.localZoneOffsetSeconds(1_768_482_000_000L),
            parsedV2.snapshot.intakeLogs.first().localZoneOffsetSeconds
        )

        // v3 JSON (with zone offsets but without preferences) leaves restoredPreferences null
        val v3Json = """
            {
              "schemaVersion": 3,
              "exportedAtMillis": 1768482000000,
              "medications": [],
              "schedules": [],
              "intakeLogs": [],
              "dosageAdjustments": [],
              "conditionProfiles": []
            }
        """.trimIndent()
        val parsedV3 = BackupManager.parseBackup(ByteArrayInputStream(v3Json.toByteArray())).getOrThrow()
        assertNull(parsedV3.restoredPreferences)

        // Future unsupported schemaVersion = 5 must be rejected cleanly
        val futureJson = """
            {
              "schemaVersion": 5,
              "exportedAtMillis": 1768482000000,
              "medications": []
            }
        """.trimIndent()
        val futureResult = BackupManager.parseBackup(ByteArrayInputStream(futureJson.toByteArray()))
        assertTrue(futureResult.isFailure)

        // Invalid schemaVersion = 0 must be rejected cleanly
        val invalidZeroJson = """
            {
              "schemaVersion": 0,
              "exportedAtMillis": 1768482000000,
              "medications": []
            }
        """.trimIndent()
        val zeroResult = BackupManager.parseBackup(ByteArrayInputStream(invalidZeroJson.toByteArray()))
        assertTrue(zeroResult.isFailure)
    }
}
