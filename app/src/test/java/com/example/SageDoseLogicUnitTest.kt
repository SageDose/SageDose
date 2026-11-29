package com.example

import com.example.data.model.BuiltInConditions
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.DoseCheckInTags
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationForm
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationScheduleEntity
import com.example.data.repository.FullDataSnapshot
import com.example.export.BackupManager
import androidx.compose.ui.graphics.luminance
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.CustomPaletteGenerator
import com.example.util.DateTimeFormatters
import com.example.util.DoseSlotMatcher
import com.example.util.DoseSupplyCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.Random

class SageDoseLogicUnitTest {

    @Test
    fun `randomized trigger stays strictly inside configured jitter window`() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 28, 6, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val base7am = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 28, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val jitterMinutes = 5
        val minAllowed = base7am - jitterMinutes * 60_000L
        val maxAllowed = base7am + jitterMinutes * 60_000L
        val rng = Random(42L)
        val distinctMinutes = mutableSetOf<Long>()

        repeat(50) {
            val rolled = ReminderScheduler.computeNextRandomizedTriggerMillis(
                hour = 7,
                minute = 0,
                jitterMinutes = jitterMinutes,
                forceTomorrow = false,
                nowMillis = nowCal.timeInMillis,
                random = rng
            )
            assertTrue("Rolled time $rolled must be >= $minAllowed", rolled >= minAllowed)
            assertTrue("Rolled time $rolled must be <= $maxAllowed", rolled <= maxAllowed)
            distinctMinutes.add(rolled / 60_000L)
        }

        assertTrue("Expected randomized distribution across multiple minutes", distinctMinutes.size > 3)
    }

    @Test
    fun `dynamic supply deduction accurately handles 1 to 2 tablets and 5mg half-tablet increments`() {
        // Case 1: 1 to 2 tablets twice daily as needed
        val tabletRangeMed = MedicationEntity(
            name = "Rx Tablet",
            form = MedicationForm.TABLET,
            doseAmount = 1.0,
            maxDoseAmount = 2.0,
            doseUnit = "tablets",
            isAsNeeded = true,
            supplyUnitsPerDose = 1.0,
            supplyUnitLabel = "tablets"
        )
        assertEquals(1.0, DoseSupplyCalculator.calculateSupplyDeduction(tabletRangeMed, 1.0), 0.001)
        assertEquals(2.0, DoseSupplyCalculator.calculateSupplyDeduction(tabletRangeMed, 2.0), 0.001)
        assertEquals(0.5, DoseSupplyCalculator.calculateSupplyDeduction(tabletRangeMed, 0.5), 0.001)

        // Case 2: 10 to 20 mg prescription (1 to 2 x 10mg tablets) with 5mg half-tablet increments
        val mgHalfStepMed = MedicationEntity(
            name = "Rx 10mg",
            form = MedicationForm.TABLET,
            doseAmount = 10.0,
            maxDoseAmount = 20.0,
            doseUnit = "mg",
            strengthPerUnit = 10.0,
            allowHalfSteps = true,
            isAsNeeded = true,
            supplyUnitsPerDose = 1.0,
            supplyUnitLabel = "tablets"
        )
        val steps = DoseSupplyCalculator.generateQuickDoseSteps(mgHalfStepMed)
        assertEquals(listOf(5.0, 10.0, 15.0, 20.0), steps.map { it.amount })
        assertEquals(0.5, DoseSupplyCalculator.calculateSupplyDeduction(mgHalfStepMed, 5.0), 0.001)
        assertEquals(1.0, DoseSupplyCalculator.calculateSupplyDeduction(mgHalfStepMed, 10.0), 0.001)
        assertEquals(1.5, DoseSupplyCalculator.calculateSupplyDeduction(mgHalfStepMed, 15.0), 0.001)
        assertEquals(2.0, DoseSupplyCalculator.calculateSupplyDeduction(mgHalfStepMed, 20.0), 0.001)
        assertEquals("½ tab", steps[0].supplySubtitle)
        assertEquals("1 tab", steps[1].supplySubtitle)
        assertEquals("1½ tabs", steps[2].supplySubtitle)
        assertEquals("2 tabs", steps[3].supplySubtitle)
    }

    @Test
    fun `backup json export and import preserves medications schedules logs and dosage history`() {
        val snapshot = FullDataSnapshot(
            medications = listOf(
                MedicationEntity(
                    id = 1L,
                    name = "Vitamin D3",
                    form = MedicationForm.TABLET,
                    doseAmount = 10.0,
                    maxDoseAmount = 20.0,
                    doseUnit = "mg",
                    strengthPerUnit = 10.0,
                    allowHalfSteps = true,
                    isAsNeeded = true,
                    jitterMinutes = 10,
                    remainingSupply = 45.0,
                    lowSupplyThreshold = 10.0,
                    refillCadenceDays = 2,
                    instructions = "Take 1 to 2 10mg tablets as needed twice daily"
                )
            ),
            schedules = listOf(
                MedicationScheduleEntity(id = 10L, medicationId = 1L, hour = 8, minute = 0),
                MedicationScheduleEntity(id = 11L, medicationId = 1L, hour = 20, minute = 0)
            ),
            intakeLogs = listOf(
                IntakeLogEntity(
                    id = 100L,
                    medicationId = 1L,
                    scheduleId = 10L,
                    scheduledDate = "2026-11-28",
                    scheduledHour = 8,
                    scheduledMinute = 0,
                    actualTimestampMillis = 1_764_342_120_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 15.0,
                    doseUnitSnapshot = "mg",
                    supplyDeductedSnapshot = 1.5,
                    feelTagsCsv = DoseCheckInTags.encode(listOf("Steady Focus", "Smooth"))
                )
            ),
            dosageAdjustments = listOf(
                DosageAdjustmentEntity(
                    id = 200L,
                    medicationId = 1L,
                    previousDoseAmount = 10.0,
                    previousMaxDoseAmount = null,
                    previousDoseUnit = "mg",
                    newDoseAmount = 10.0,
                    newMaxDoseAmount = 20.0,
                    newDoseUnit = "mg",
                    adjustedAtMillis = 1_764_000_000_000L,
                    reason = "Allow 1-2 tablets as needed"
                )
            )
        )

        val out = ByteArrayOutputStream()
        BackupManager.writeBackup(out, snapshot)
        val parsed = BackupManager.parseBackup(ByteArrayInputStream(out.toByteArray())).getOrThrow()

        assertEquals(1, parsed.medicationCount)
        assertEquals(2, parsed.scheduleCount)
        assertEquals(1, parsed.intakeLogCount)
        assertEquals(1, parsed.dosageAdjustmentCount)
        val restoredMed = parsed.snapshot.medications.first()
        assertEquals("Vitamin D3", restoredMed.name)
        assertEquals(10, restoredMed.jitterMinutes)
        assertEquals(20.0, restoredMed.maxDoseAmount ?: 0.0, 0.001)
        assertEquals(10.0, restoredMed.strengthPerUnit ?: 0.0, 0.001)
        assertTrue(restoredMed.allowHalfSteps)
        assertTrue(restoredMed.isAsNeeded)
        assertEquals(1.5, parsed.snapshot.intakeLogs.first().supplyDeductedSnapshot, 0.001)
        assertEquals(
            listOf("Steady Focus", "Smooth"),
            DoseCheckInTags.parse(parsed.snapshot.intakeLogs.first().feelTagsCsv)
        )
    }

    @Test
    fun `refill forecast maintains continuity between actual logged consumption and dual typical vs max days`() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 29, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = nowCal.timeInMillis

        // 10 to 20 mg twice daily (1 to 2 x 10mg tablets, splittable in 5mg half-steps)
        val med = MedicationEntity(
            id = 7L,
            name = "Focus Rx",
            form = MedicationForm.TABLET,
            doseAmount = 10.0,
            maxDoseAmount = 20.0,
            doseUnit = "mg",
            strengthPerUnit = 10.0,
            allowHalfSteps = true,
            isAsNeeded = true,
            remainingSupply = 30.0,
            lowSupplyThreshold = 10.0,
            supplyUnitLabel = "tablets"
        )

        // Variable-dose med should route notification Take action to Quick Dose Picker
        assertTrue(DoseSupplyCalculator.requiresDosePickerOnNotification(med))

        // Before 3 logged days -> falls back to scheduled baseline (2 tabs/day typical, 4 tabs/day max)
        val baselineForecast = DoseSupplyCalculator.computeRefillForecast(
            medication = med,
            enabledScheduleCount = 2,
            medicationLogs = emptyList(),
            nowMillis = nowMillis
        )
        assertFalse(baselineForecast.usingActualHistory)
        assertEquals(2.0, baselineForecast.typicalDailyBurn, 0.001)
        assertEquals(4.0, baselineForecast.maxDailyBurn, 0.001)
        assertEquals(15, baselineForecast.typicalDaysLeft)
        assertEquals(7, baselineForecast.maxDoseDaysLeft)

        // Log 4 consecutive days where user actually takes 3 tablets/day (1.5 morning + 1.5 afternoon = 3/day)
        val logs = (0..3).flatMap { daysAgo ->
            val iso = DateTimeFormatters.isoDateDaysAgo(daysAgo, nowMillis)
            listOf(
                IntakeLogEntity(
                    medicationId = 7L,
                    scheduleId = 1L,
                    scheduledDate = iso,
                    scheduledHour = 8,
                    scheduledMinute = 0,
                    actualTimestampMillis = nowMillis - daysAgo * 86_400_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 15.0,
                    doseUnitSnapshot = "mg",
                    supplyDeductedSnapshot = 1.5
                ),
                IntakeLogEntity(
                    medicationId = 7L,
                    scheduleId = 2L,
                    scheduledDate = iso,
                    scheduledHour = 14,
                    scheduledMinute = 0,
                    actualTimestampMillis = nowMillis - daysAgo * 86_400_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 15.0,
                    doseUnitSnapshot = "mg",
                    supplyDeductedSnapshot = 1.5
                )
            )
        }

        val liveForecast = DoseSupplyCalculator.computeRefillForecast(
            medication = med,
            enabledScheduleCount = 2,
            medicationLogs = logs,
            nowMillis = nowMillis
        )
        assertTrue(liveForecast.usingActualHistory)
        assertEquals(3.0, liveForecast.typicalDailyBurn, 0.001)
        assertEquals(4.0, liveForecast.maxDailyBurn, 0.001)
        assertEquals(10, liveForecast.typicalDaysLeft) // 30 / 3.0 = 10d typical
        assertEquals(7, liveForecast.maxDoseDaysLeft)  // 30 / 4.0 = 7d at max
        assertTrue(liveForecast.hasDistinctMaxRange)

        // Double-dose guard window checks
        val twoHoursAgo = nowMillis - 120 * 60_000L
        val fourHoursAgo = nowMillis - 240 * 60_000L
        assertTrue(DoseSupplyCalculator.isWithinDoubleDoseWindow(twoHoursAgo, guardMinutes = 180, nowMillis = nowMillis))
        assertFalse(DoseSupplyCalculator.isWithinDoubleDoseWindow(fourHoursAgo, guardMinutes = 180, nowMillis = nowMillis))
        assertFalse(DoseSupplyCalculator.isWithinDoubleDoseWindow(twoHoursAgo, guardMinutes = 0, nowMillis = nowMillis))
    }

    @Test
    fun `dynamic condition resolver adapts check-in tags for asthma, multi-condition, custom conditions, and inhalers`() {
        val customArthritis = ConditionProfileEntity(
            stableKey = "custom_arthritis",
            name = "Arthritis",
            responseTagsCsv = DoseCheckInTags.encode(listOf("Joints Looser", "Less Swelling", "Stomach Upset")),
            triggerTagsCsv = DoseCheckInTags.encode(listOf("Cold Weather", "Long Walk")),
            isBuiltIn = false,
            sortOrder = 100
        )
        val allProfiles = BuiltInConditions.defaults + customArthritis

        // 1. Asthma rescue inhaler -> asthma relief + asthma triggers + puff-based supply
        val albuterol = MedicationEntity(
            name = "Albuterol HFA",
            form = MedicationForm.INHALER,
            doseAmount = 2.0,
            doseUnit = "puffs",
            supplyUnitLabel = "puffs",
            conditionKeysCsv = BuiltInConditions.KEY_ASTHMA,
            medicationRole = MedicationRole.RESCUE
        )
        assertTrue(ConditionTagResolver.isPuffBasedSupply(albuterol))
        val asthmaPrompt = ConditionTagResolver.resolveCheckInPrompt(albuterol, allProfiles)
        assertEquals(listOf("Asthma"), asthmaPrompt.conditionNames)
        assertTrue("Breathing Clear" in asthmaPrompt.responseTags)
        assertTrue("Wheeze Eased" in asthmaPrompt.responseTags)
        assertTrue("Pollen / Allergens" in asthmaPrompt.triggerTags)
        assertTrue("Cold Air" in asthmaPrompt.triggerTags)
        assertTrue("Exercise" in asthmaPrompt.triggerTags)

        // 2. Multi-condition (Asthma + Allergies) -> merges & deduplicates responses and triggers
        val dualMed = MedicationEntity(
            name = "Montelukast",
            form = MedicationForm.TABLET,
            doseAmount = 10.0,
            doseUnit = "mg",
            conditionKeysCsv = ConditionTagResolver.encodeConditionKeys(
                listOf(BuiltInConditions.KEY_ASTHMA, BuiltInConditions.KEY_ALLERGIES)
            ),
            medicationRole = MedicationRole.CONTROLLER
        )
        assertFalse(ConditionTagResolver.isPuffBasedSupply(dualMed))
        val mergedPrompt = ConditionTagResolver.resolveCheckInPrompt(dualMed, allProfiles)
        assertEquals(listOf("Asthma", "Allergies"), mergedPrompt.conditionNames)
        assertTrue("Breathing Clear" in mergedPrompt.responseTags)
        assertTrue("Clear Sinuses" in mergedPrompt.responseTags)
        assertTrue("Exercise" in mergedPrompt.triggerTags)
        assertTrue("Pets / Dander" in mergedPrompt.triggerTags)
        assertEquals(mergedPrompt.responseTags.distinct().size, mergedPrompt.responseTags.size)

        // 3. Custom condition -> surfaces user's custom responses and triggers
        val customMed = MedicationEntity(
            name = "Meloxicam",
            form = MedicationForm.TABLET,
            doseAmount = 15.0,
            doseUnit = "mg",
            conditionKeysCsv = "custom_arthritis"
        )
        val customPrompt = ConditionTagResolver.resolveCheckInPrompt(customMed, allProfiles)
        assertEquals(listOf("Arthritis"), customPrompt.conditionNames)
        assertEquals(listOf("Joints Looser", "Less Swelling", "Stomach Upset"), customPrompt.responseTags)
        assertEquals(listOf("Cold Weather", "Long Walk"), customPrompt.triggerTags)

        // 4. Untagged inhaler automatically falls back to Asthma relief & triggers
        val untaggedInhaler = MedicationEntity(
            name = "Symbicort",
            form = MedicationForm.INHALER,
            doseAmount = 2.0,
            doseUnit = "puffs",
            supplyUnitLabel = "puffs",
            conditionKeysCsv = ""
        )
        val fallbackInhalerPrompt = ConditionTagResolver.resolveCheckInPrompt(untaggedInhaler, allProfiles)
        assertTrue("Breathing Clear" in fallbackInhalerPrompt.responseTags)
        assertTrue("Cold Air" in fallbackInhalerPrompt.triggerTags)
    }

    @Test
    fun `backup v2 preserves condition profiles, medication roles, condition tags, and trigger tags while reading v1 backups`() {
        val customProfile = ConditionProfileEntity(
            stableKey = "custom_gerd",
            name = "GERD",
            responseTagsCsv = DoseCheckInTags.encode(listOf("Reflux Calmed", "Still Burning")),
            triggerTagsCsv = DoseCheckInTags.encode(listOf("Coffee", "Spicy Food")),
            isBuiltIn = false,
            sortOrder = 100
        )
        val snapshot = FullDataSnapshot(
            medications = listOf(
                MedicationEntity(
                    id = 5L,
                    name = "Albuterol Rescue",
                    form = MedicationForm.INHALER,
                    doseAmount = 1.0,
                    maxDoseAmount = 2.0,
                    doseUnit = "puffs",
                    supplyUnitLabel = "puffs",
                    remainingSupply = 180.0,
                    lowSupplyThreshold = 30.0,
                    isAsNeeded = true,
                    conditionKeysCsv = "asthma,allergies",
                    medicationRole = MedicationRole.RESCUE
                )
            ),
            schedules = listOf(MedicationScheduleEntity(id = 50L, medicationId = 5L, hour = 8, minute = 0)),
            intakeLogs = listOf(
                IntakeLogEntity(
                    id = 500L,
                    medicationId = 5L,
                    scheduleId = null,
                    scheduledDate = "2026-11-29",
                    scheduledHour = 10,
                    scheduledMinute = 15,
                    actualTimestampMillis = 1_764_440_000_000L,
                    status = IntakeStatus.TAKEN,
                    doseAmountSnapshot = 2.0,
                    doseUnitSnapshot = "puffs",
                    supplyDeductedSnapshot = 2.0,
                    feelTagsCsv = DoseCheckInTags.encode(listOf("Breathing Clear", "Chest Looser")),
                    triggerTagsCsv = DoseCheckInTags.encode(listOf("Exercise", "Cold Air"))
                )
            ),
            dosageAdjustments = emptyList(),
            conditionProfiles = BuiltInConditions.defaults + customProfile
        )

        val out = ByteArrayOutputStream()
        BackupManager.writeBackup(out, snapshot)
        val parsed = BackupManager.parseBackup(ByteArrayInputStream(out.toByteArray())).getOrThrow()

        assertEquals(7, parsed.conditionProfileCount)
        val restoredMed = parsed.snapshot.medications.first()
        assertEquals(MedicationRole.RESCUE, restoredMed.medicationRole)
        assertEquals("asthma,allergies", restoredMed.conditionKeysCsv)
        val restoredLog = parsed.snapshot.intakeLogs.first()
        assertEquals(listOf("Exercise", "Cold Air"), DoseCheckInTags.parse(restoredLog.triggerTagsCsv))
        assertTrue(parsed.snapshot.conditionProfiles.any { it.stableKey == "custom_gerd" && !it.isBuiltIn })

        // Backward compatibility: v1 backup JSON without conditionProfiles, medicationRole, or triggerTagsCsv
        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "exportedAtMillis": 1764000000000,
              "medications": [
                {
                  "id": 1,
                  "name": "Legacy Med",
                  "form": "TABLET",
                  "doseAmount": 1.0,
                  "doseUnit": "tablets"
                }
              ],
              "schedules": [],
              "intakeLogs": [
                {
                  "id": 10,
                  "medicationId": 1,
                  "scheduledDate": "2026-11-20",
                  "scheduledHour": 8,
                  "scheduledMinute": 0,
                  "actualTimestampMillis": 1764000000000,
                  "status": "TAKEN",
                  "doseAmountSnapshot": 1.0,
                  "doseUnitSnapshot": "tablets",
                  "supplyDeductedSnapshot": 1.0
                }
              ],
              "dosageAdjustments": []
            }
        """.trimIndent()
        val parsedLegacy = BackupManager.parseBackup(ByteArrayInputStream(legacyV1Json.toByteArray())).getOrThrow()
        assertEquals(1, parsedLegacy.medicationCount)
        assertEquals(0, parsedLegacy.conditionProfileCount)
        assertEquals(MedicationRole.STANDARD, parsedLegacy.snapshot.medications.first().medicationRole)
        assertEquals("", parsedLegacy.snapshot.medications.first().conditionKeysCsv)
        assertEquals("", parsedLegacy.snapshot.intakeLogs.first().triggerTagsCsv)
    }

    @Test
    fun `dose slot matcher preserves taken state for orphaned scheduled logs without matching unscheduled boosters`() {
        val morningSlot = MedicationScheduleEntity(id = 20L, medicationId = 3L, hour = 5, minute = 0)
        val eveningSlot = MedicationScheduleEntity(id = 21L, medicationId = 3L, hour = 17, minute = 0)
        val validIds = setOf(20L, 21L)

        // Log originally recorded against old deleted scheduleId = 5 for the 5:00 AM slot
        val orphanedMorningLog = IntakeLogEntity(
            id = 101L,
            medicationId = 3L,
            scheduleId = 5L,
            scheduledDate = "2026-11-29",
            scheduledHour = 5,
            scheduledMinute = 0,
            actualTimestampMillis = 1_764_430_000_000L,
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = 1.0,
            doseUnitSnapshot = "puffs",
            supplyDeductedSnapshot = 1.0
        )
        // Unscheduled PRN booster taken at 5:00 PM must NOT mark the 5:00 PM scheduled slot as taken
        val unscheduledEveningBooster = IntakeLogEntity(
            id = 102L,
            medicationId = 3L,
            scheduleId = null,
            scheduledDate = "2026-11-29",
            scheduledHour = 17,
            scheduledMinute = 0,
            actualTimestampMillis = 1_764_470_000_000L,
            status = IntakeStatus.TAKEN,
            doseAmountSnapshot = 1.0,
            doseUnitSnapshot = "puffs",
            supplyDeductedSnapshot = 1.0
        )

        val matchedMorning = DoseSlotMatcher.findMatchingLog(
            dayLogsForMedication = listOf(orphanedMorningLog, unscheduledEveningBooster),
            schedule = morningSlot,
            validScheduleIds = validIds
        )
        assertEquals(101L, matchedMorning?.id)

        val matchedEvening = DoseSlotMatcher.findMatchingLog(
            dayLogsForMedication = listOf(orphanedMorningLog, unscheduledEveningBooster),
            schedule = eveningSlot,
            validScheduleIds = validIds
        )
        assertNull(matchedEvening)
    }

    @Test
    fun `custom palette generator converts hex and hsv accurately and builds accessible light and dark schemes`() {
        val teal = 0xFF2B6E68.toInt()
        assertEquals("#2B6E68", CustomPaletteGenerator.formatHexRgb(teal))
        assertEquals(teal, CustomPaletteGenerator.parseHexRgb("#2b6e68"))
        assertEquals(teal, CustomPaletteGenerator.parseHexRgb("2B6E68"))
        assertNull(CustomPaletteGenerator.parseHexRgb("#12345"))
        assertNull(CustomPaletteGenerator.parseHexRgb("#GGGGGG"))

        val hsv = CustomPaletteGenerator.rgbToHsv(teal)
        val roundTripped = CustomPaletteGenerator.hsvToArgb(hsv.hue, hsv.saturation, hsv.value)
        assertEquals(teal, roundTripped)

        val (sec, tert) = CustomPaletteGenerator.harmonizeAccentsFromPrimary(teal)
        assertTrue((sec ushr 24) == 0xFF)
        assertTrue((tert ushr 24) == 0xFF)

        val light = CustomPaletteGenerator.buildCustomColorScheme(teal, sec, tert, darkTheme = false)
        val dark = CustomPaletteGenerator.buildCustomColorScheme(teal, sec, tert, darkTheme = true)

        assertTrue(light.background.luminance() > 0.85f)
        assertTrue(dark.background.luminance() < 0.08f)
        assertTrue(dark.primary.luminance() > light.primary.luminance())
    }
}
