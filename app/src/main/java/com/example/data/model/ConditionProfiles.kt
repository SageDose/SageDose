package com.example.data.model

data class CheckInPromptConfig(
    val conditionNames: List<String>,
    val subtitle: String,
    val responseTags: List<String>,
    val triggerTags: List<String>,
    val primaryConditionKey: String?,
    val notePlaceholder: String
)

object BuiltInConditions {
    const val KEY_ASTHMA = "asthma"
    const val KEY_ADHD = "adhd"
    const val KEY_ALLERGIES = "allergies"
    const val KEY_MIGRAINE = "migraine"
    const val KEY_ANXIETY = "anxiety"
    const val KEY_GENERAL = "general"

    val defaults: List<ConditionProfileEntity> = listOf(
        ConditionProfileEntity(
            stableKey = KEY_ASTHMA,
            name = "Asthma",
            responseTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Breathing Clear",
                    "Chest Looser",
                    "Wheeze Eased",
                    "Still Tight",
                    "Shaky / Jittery",
                    "Fast Heartbeat",
                    "Needed Extra Puff",
                    "Throat Irritation"
                )
            ),
            triggerTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Pollen / Allergens",
                    "Exercise",
                    "Cold Air",
                    "Smoke / Dust",
                    "Nighttime",
                    "Stress",
                    "Illness / Cold"
                )
            ),
            isBuiltIn = true,
            sortOrder = 0
        ),
        ConditionProfileEntity(
            stableKey = KEY_ADHD,
            name = "ADHD",
            responseTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Steady Focus",
                    "Smooth",
                    "Calm",
                    "Wore Off Early",
                    "Mild Jitters",
                    "Low Appetite",
                    "Rebound / Crash",
                    "Headache"
                )
            ),
            triggerTagsCsv = "",
            isBuiltIn = true,
            sortOrder = 1
        ),
        ConditionProfileEntity(
            stableKey = KEY_ALLERGIES,
            name = "Allergies",
            responseTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Clear Sinuses",
                    "Less Itching",
                    "Breathing Easier",
                    "Drowsy",
                    "Dry Mouth",
                    "Still Congested"
                )
            ),
            triggerTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "High Pollen",
                    "Pets / Dander",
                    "Dust / Mold",
                    "Outdoors",
                    "Seasonal Change"
                )
            ),
            isBuiltIn = true,
            sortOrder = 2
        ),
        ConditionProfileEntity(
            stableKey = KEY_MIGRAINE,
            name = "Migraine",
            responseTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Pain Eased",
                    "Nausea Better",
                    "Less Light Sensitivity",
                    "Drowsy",
                    "Still Throbbing",
                    "Rebound Pain"
                )
            ),
            triggerTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Early Aura",
                    "Bright Light / Screens",
                    "Stress",
                    "Weather Change",
                    "Poor Sleep",
                    "Dehydration"
                )
            ),
            isBuiltIn = true,
            sortOrder = 3
        ),
        ConditionProfileEntity(
            stableKey = KEY_ANXIETY,
            name = "Anxiety",
            responseTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Calmer",
                    "Grounded",
                    "Racing Thoughts Eased",
                    "Drowsy",
                    "Still On Edge",
                    "Physical Tension",
                    "Sleep Improved"
                )
            ),
            triggerTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Work / Stress",
                    "Crowds / Social",
                    "Poor Sleep",
                    "Caffeine",
                    "Overwhelmed"
                )
            ),
            isBuiltIn = true,
            sortOrder = 4
        ),
        ConditionProfileEntity(
            stableKey = KEY_GENERAL,
            name = "General",
            responseTagsCsv = DoseCheckInTags.encode(
                listOf(
                    "Felt Better",
                    "No Side Effects",
                    "Mild Nausea",
                    "Fatigue",
                    "Dizziness",
                    "Took With Food",
                    "Wore Off Early"
                )
            ),
            triggerTagsCsv = "",
            isBuiltIn = true,
            sortOrder = 5
        )
    )

    fun defaultForKey(stableKey: String): ConditionProfileEntity? {
        return defaults.firstOrNull { it.stableKey == stableKey }
    }
}

object ConditionTagResolver {

    fun parseConditionKeys(csv: String): List<String> {
        if (csv.isBlank()) return emptyList()
        return csv.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun encodeConditionKeys(keys: Collection<String>): String {
        return keys
            .map { it.trim().lowercase().replace(",", "") }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")
    }

    fun isPuffBasedSupply(medication: MedicationEntity): Boolean {
        if (medication.form == MedicationForm.INHALER) return true
        val supplyLower = medication.supplyUnitLabel.trim().lowercase()
        val doseLower = medication.doseUnit.trim().lowercase()
        return supplyLower.startsWith("puff") ||
            supplyLower.startsWith("actuation") ||
            doseLower.startsWith("puff") ||
            doseLower.startsWith("actuation")
    }

    fun medicationMatchesCondition(medication: MedicationEntity, conditionKey: String?): Boolean {
        if (conditionKey.isNullOrBlank()) return true
        return conditionKey.trim().lowercase() in parseConditionKeys(medication.conditionKeysCsv)
    }

    fun resolveConditionNames(
        medication: MedicationEntity,
        allProfiles: List<ConditionProfileEntity>
    ): List<String> {
        val lookup = effectiveProfiles(allProfiles).associateBy { it.stableKey }
        return parseConditionKeys(medication.conditionKeysCsv)
            .mapNotNull { key -> lookup[key]?.name }
    }

    fun resolveCheckInPrompt(
        medication: MedicationEntity?,
        allProfiles: List<ConditionProfileEntity>
    ): CheckInPromptConfig {
        val profiles = effectiveProfiles(allProfiles)
        val lookup = profiles.associateBy { it.stableKey }
        val attachedKeys = medication?.let { parseConditionKeys(it.conditionKeysCsv) }.orEmpty()
        val matchedProfiles = attachedKeys.mapNotNull { lookup[it] }

        if (matchedProfiles.isEmpty()) {
            // Backward-compatible fallback for untagged medications: combine General + ADHD presets
            val general = lookup[BuiltInConditions.KEY_GENERAL] ?: BuiltInConditions.defaultForKey(BuiltInConditions.KEY_GENERAL)!!
            val adhd = lookup[BuiltInConditions.KEY_ADHD] ?: BuiltInConditions.defaultForKey(BuiltInConditions.KEY_ADHD)!!
            val isInhaler = medication != null && isPuffBasedSupply(medication)
            if (isInhaler) {
                val asthma = lookup[BuiltInConditions.KEY_ASTHMA] ?: BuiltInConditions.defaultForKey(BuiltInConditions.KEY_ASTHMA)!!
                return CheckInPromptConfig(
                    conditionNames = listOf(asthma.name),
                    subtitle = "${asthma.name} • Relief & Triggers",
                    responseTags = DoseCheckInTags.parse(asthma.responseTagsCsv),
                    triggerTags = DoseCheckInTags.parse(asthma.triggerTagsCsv),
                    primaryConditionKey = asthma.stableKey,
                    notePlaceholder = "e.g., Breathing eased after 10 min, cold morning air"
                )
            }
            val mergedResponses = (DoseCheckInTags.parse(general.responseTagsCsv) + DoseCheckInTags.parse(adhd.responseTagsCsv)).distinct()
            return CheckInPromptConfig(
                conditionNames = emptyList(),
                subtitle = "General Check-In • Tag a condition on Meds to tailor options",
                responseTags = mergedResponses,
                triggerTags = emptyList(),
                primaryConditionKey = BuiltInConditions.KEY_GENERAL,
                notePlaceholder = "e.g., Felt steady after 30 min, took with breakfast"
            )
        }

        val mergedResponses = matchedProfiles
            .flatMap { DoseCheckInTags.parse(it.responseTagsCsv) }
            .distinct()
        val mergedTriggers = matchedProfiles
            .flatMap { DoseCheckInTags.parse(it.triggerTagsCsv) }
            .distinct()
        val names = matchedProfiles.map { it.name }
        val joinedNames = names.joinToString(" + ")
        val subtitle = if (mergedTriggers.isNotEmpty()) {
            "$joinedNames • Relief & Triggers"
        } else {
            "$joinedNames • Effect & Tolerability"
        }

        val placeholder = when {
            BuiltInConditions.KEY_ASTHMA in attachedKeys ->
                "e.g., Breathing cleared in 10 min, used before jog"
            BuiltInConditions.KEY_MIGRAINE in attachedKeys ->
                "e.g., Caught early during aura, rested in dim room"
            BuiltInConditions.KEY_ALLERGIES in attachedKeys ->
                "e.g., High pollen today, sinuses cleared within an hour"
            BuiltInConditions.KEY_ANXIETY in attachedKeys ->
                "e.g., Helped settle chest tightness before meeting"
            BuiltInConditions.KEY_ADHD in attachedKeys ->
                "e.g., Wore off around 3:30 PM, took with breakfast"
            else ->
                "e.g., Felt relief after 20 min, no side effects"
        }

        return CheckInPromptConfig(
            conditionNames = names,
            subtitle = subtitle,
            responseTags = mergedResponses.ifEmpty { DoseCheckInTags.parse(BuiltInConditions.defaultForKey(BuiltInConditions.KEY_GENERAL)!!.responseTagsCsv) },
            triggerTags = mergedTriggers,
            primaryConditionKey = matchedProfiles.firstOrNull()?.stableKey,
            notePlaceholder = placeholder
        )
    }

    fun generateCustomStableKey(name: String, existingKeys: Set<String>): String {
        val slug = name.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "condition" }
        val base = "custom_$slug"
        if (base !in existingKeys) return base
        var idx = 2
        while ("${base}_$idx" in existingKeys) {
            idx++
        }
        return "${base}_$idx"
    }

    private fun effectiveProfiles(allProfiles: List<ConditionProfileEntity>): List<ConditionProfileEntity> {
        return if (allProfiles.isEmpty()) BuiltInConditions.defaults else allProfiles
    }
}
