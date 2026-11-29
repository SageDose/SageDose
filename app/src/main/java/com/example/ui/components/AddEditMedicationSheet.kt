package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationForm
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationWithSchedules
import com.example.data.repository.ScheduleTimeInput
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import kotlin.math.roundToInt

private val CommonDoseUnits = listOf("tablets", "capsules", "mg", "mcg", "g", "mL", "IU", "drops", "puffs")
private val JitterPresets = listOf(5, 10, 15, 20, 30)
private val RefillCadenceOptions = listOf(
    1 to "Daily",
    2 to "Every 2 days",
    7 to "Weekly"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditMedicationSheet(
    existing: MedicationWithSchedules?,
    conditionProfiles: List<ConditionProfileEntity>,
    onCreateCondition: (
        name: String,
        responseTags: List<String>,
        triggerTags: List<String>,
        onCreated: (ConditionProfileEntity) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit,
    onSave: (MedicationEntity, List<ScheduleTimeInput>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(existing) { mutableStateOf(existing?.medication?.name ?: "") }
    var form by remember(existing) { mutableStateOf(existing?.medication?.form ?: MedicationForm.TABLET) }
    var medicationRole by remember(existing) {
        mutableStateOf(existing?.medication?.medicationRole ?: MedicationRole.STANDARD)
    }
    var selectedConditionKeys by remember(existing) {
        mutableStateOf(
            existing?.medication?.let { ConditionTagResolver.parseConditionKeys(it.conditionKeysCsv).toSet() }
                ?: emptySet()
        )
    }
    var showCreateConditionDialog by remember { mutableStateOf(false) }

    var doseAmountText by remember(existing) {
        mutableStateOf(
            existing?.medication?.doseAmount?.let { DateTimeFormatters.formatAmount(it).replace(",", "") } ?: ""
        )
    }
    var hasDoseRange by remember(existing) {
        mutableStateOf(
            existing?.medication?.maxDoseAmount != null &&
                existing.medication.maxDoseAmount > existing.medication.doseAmount
        )
    }
    var maxDoseAmountText by remember(existing) {
        mutableStateOf(
            existing?.medication?.maxDoseAmount?.let { DateTimeFormatters.formatAmount(it).replace(",", "") } ?: ""
        )
    }
    var isAsNeeded by remember(existing) {
        mutableStateOf(existing?.medication?.isAsNeeded ?: false)
    }
    var doseUnit by remember(existing) { mutableStateOf(existing?.medication?.doseUnit ?: "tablets") }
    var strengthPerUnitText by remember(existing) {
        mutableStateOf(
            existing?.medication?.strengthPerUnit?.let { DateTimeFormatters.formatAmount(it).replace(",", "") } ?: ""
        )
    }
    var allowHalfSteps by remember(existing) {
        mutableStateOf(existing?.medication?.allowHalfSteps ?: false)
    }
    var supplyUnitsPerDoseText by remember(existing) {
        mutableStateOf(
            existing?.medication?.supplyUnitsPerDose?.let { DateTimeFormatters.formatAmount(it).replace(",", "") }
                ?: "1"
        )
    }
    var supplyUnitLabel by remember(existing) { mutableStateOf(existing?.medication?.supplyUnitLabel ?: "tablets") }
    var jitterSlider by remember(existing) {
        mutableFloatStateOf((existing?.medication?.jitterMinutes ?: 5).coerceIn(5, 30).toFloat())
    }
    var remainingSupplyText by remember(existing) {
        mutableStateOf(
            existing?.medication?.remainingSupply?.let { DateTimeFormatters.formatAmount(it).replace(",", "") } ?: "30"
        )
    }
    var lowThresholdText by remember(existing) {
        mutableStateOf(
            existing?.medication?.lowSupplyThreshold?.let { DateTimeFormatters.formatAmount(it).replace(",", "") }
                ?: "7"
        )
    }
    var refillCadenceDays by remember(existing) { mutableIntStateOf(existing?.medication?.refillCadenceDays ?: 1) }
    var instructions by remember(existing) { mutableStateOf(existing?.medication?.instructions ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val scheduleTimes = remember(existing) {
        mutableStateListOf<ScheduleTimeInput>().apply {
            val initial = existing?.schedules
                ?.sortedWith(compareBy({ it.hour }, { it.minute }))
                ?.map { ScheduleTimeInput(it.hour, it.minute) }
                ?: listOf(ScheduleTimeInput(7, 0))
            addAll(initial)
        }
    }

    var showTimePicker by remember { mutableStateOf(false) }
    val isPuffBased = form == MedicationForm.INHALER ||
        supplyUnitLabel.trim().lowercase().startsWith("puff") ||
        doseUnit.trim().lowercase().startsWith("puff")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "Add Medication" else "Edit Medication",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorText = null },
                label = { Text("Medication Name") },
                placeholder = { Text("e.g., Albuterol Inhaler, Symbicort, Adderall") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("medication_name_input"),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Conditions & Check-In Profile Tags
            Text(
                text = "Conditions (tailors check-in prompts & reports)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                conditionProfiles.forEach { profile ->
                    val isSelected = profile.stableKey in selectedConditionKeys
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedConditionKeys = if (isSelected) {
                                selectedConditionKeys - profile.stableKey
                            } else {
                                selectedConditionKeys + profile.stableKey
                            }
                        },
                        label = { Text(profile.name) },
                        modifier = Modifier.testTag("med_condition_chip_${profile.stableKey}")
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { showCreateConditionDialog = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("New Condition") },
                    modifier = Modifier.testTag("med_sheet_new_condition_chip")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Form",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MedicationForm.entries.forEach { item ->
                    FilterChip(
                        selected = form == item,
                        onClick = {
                            form = item
                            if (existing == null) {
                                doseUnit = item.defaultUnit
                                supplyUnitLabel = when (item) {
                                    MedicationForm.TABLET -> "tablets"
                                    MedicationForm.CAPSULE -> "capsules"
                                    MedicationForm.LIQUID -> "mL"
                                    MedicationForm.DROPS -> "drops"
                                    MedicationForm.INHALER -> "puffs"
                                    MedicationForm.INJECTION -> "doses"
                                    MedicationForm.OTHER -> "doses"
                                }
                                if (item == MedicationForm.INHALER) {
                                    remainingSupplyText = "200"
                                    lowThresholdText = "30"
                                    if (doseAmountText.isBlank()) {
                                        doseAmountText = "2"
                                    }
                                }
                            }
                        },
                        label = { Text(item.displayName) },
                        modifier = Modifier.testTag("med_form_chip_${item.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Medication Role (Rescue vs Controller vs Standard)
            Text(
                text = if (isPuffBased) "Inhaler Role" else "Medication Role (optional)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MedicationRole.entries.forEach { role ->
                    FilterChip(
                        selected = medicationRole == role,
                        onClick = {
                            medicationRole = role
                            if (role == MedicationRole.RESCUE) {
                                isAsNeeded = true
                            }
                        },
                        label = { Text(role.displayName) },
                        modifier = Modifier.testTag("med_role_chip_${role.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = doseAmountText,
                    onValueChange = { doseAmountText = it; errorText = null },
                    label = { Text(if (hasDoseRange) "Min Dose" else "Dose Amount") },
                    placeholder = { Text(if (hasDoseRange) "1" else "e.g., 1 or 500") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("medication_dose_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                if (hasDoseRange) {
                    OutlinedTextField(
                        value = maxDoseAmountText,
                        onValueChange = { maxDoseAmountText = it; errorText = null },
                        label = { Text("Max Dose") },
                        placeholder = { Text("2") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("medication_max_dose_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
                OutlinedTextField(
                    value = doseUnit,
                    onValueChange = { doseUnit = it },
                    label = { Text("Unit") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CommonDoseUnits.forEach { unit ->
                    FilterChip(
                        selected = doseUnit == unit,
                        onClick = { doseUnit = unit },
                        label = { Text(unit) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val showStrengthField = DoseSupplyCalculator.usesStrengthConversion(doseUnit, supplyUnitLabel) ||
                strengthPerUnitText.isNotBlank()
            val singularSupply = DoseSupplyCalculator.shortSupplyUnit(1.0, supplyUnitLabel)

            if (showStrengthField) {
                OutlinedTextField(
                    value = strengthPerUnitText,
                    onValueChange = { strengthPerUnitText = it; errorText = null },
                    label = { Text("Strength per 1 $singularSupply ($doseUnit)") },
                    placeholder = { Text("e.g., 10 (for 10 $doseUnit $singularSupply)") },
                    supportingText = {
                        Text("Used to automatically deduct exact whole or half $supplyUnitLabel when logging in $doseUnit.")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("medication_strength_per_unit_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Flexible Dose Range",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "e.g., take 1 to 2 tablets or 10 to 20 mg per dose",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = hasDoseRange,
                            onCheckedChange = { enabled ->
                                hasDoseRange = enabled
                                if (enabled && maxDoseAmountText.isBlank()) {
                                    val base = doseAmountText.trim().toDoubleOrNull()
                                    if (base != null && base > 0.0) {
                                        maxDoseAmountText = DateTimeFormatters.formatAmount(base * 2).replace(",", "")
                                    } else {
                                        doseAmountText = "1"
                                        maxDoseAmountText = "2"
                                    }
                                }
                            },
                            modifier = Modifier.testTag("flexible_dose_range_switch")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow Half-Tablet / Half-Step Doses",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (showStrengthField) {
                                    val strengthVal = strengthPerUnitText.trim().toDoubleOrNull()
                                    if (strengthVal != null && strengthVal > 0.0) {
                                        "Adds ${DateTimeFormatters.formatAmount(strengthVal / 2.0)} $doseUnit (½ $singularSupply) step buttons"
                                    } else {
                                        "Split tablets in half (e.g., 5 mg steps on a 10 mg tablet)"
                                    }
                                } else {
                                    "Adds ½ $singularSupply increments (e.g., ½, 1, 1½, 2)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = allowHalfSteps,
                            onCheckedChange = { allowHalfSteps = it },
                            modifier = Modifier.testTag("allow_half_steps_switch")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "As Needed (PRN)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Optional dose — mark 'Not Needed' when symptoms don't require it",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isAsNeeded,
                            onCheckedChange = { isAsNeeded = it },
                            modifier = Modifier.testTag("as_needed_prn_switch")
                        )
                    }
                }
            }

            // Live Dynamic Supply Preview
            val previewMin = doseAmountText.trim().toDoubleOrNull()
            if (previewMin != null && previewMin > 0.0) {
                val previewMax = if (hasDoseRange) {
                    maxDoseAmountText.trim().toDoubleOrNull()?.takeIf { it > previewMin }
                } else {
                    null
                }
                val previewStrength = strengthPerUnitText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
                val previewFallbackSupply = supplyUnitsPerDoseText.trim().toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
                val previewEntity = MedicationEntity(
                    name = name.ifBlank { "Preview" },
                    form = form,
                    doseAmount = previewMin,
                    maxDoseAmount = previewMax,
                    doseUnit = doseUnit.ifBlank { "tablets" },
                    strengthPerUnit = previewStrength,
                    allowHalfSteps = allowHalfSteps,
                    supplyUnitsPerDose = previewFallbackSupply,
                    supplyUnitLabel = supplyUnitLabel.ifBlank { "tablets" }
                )
                val previewSteps = DoseSupplyCalculator.generateQuickDoseSteps(previewEntity)
                if (previewSteps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = "Dynamic Supply Deduction Preview",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val summaryLine = previewSteps.joinToString("  •  ") { opt ->
                                val doseTxt = if (DoseSupplyCalculator.isStrengthUnit(previewEntity.doseUnit)) {
                                    opt.primaryLabel
                                } else {
                                    "${opt.primaryLabel} ${previewEntity.doseUnit}"
                                }
                                "$doseTxt → -${DoseSupplyCalculator.formatSupplyBadge(opt.supplyUnits, previewEntity.supplyUnitLabel)}"
                            }
                            Text(
                                text = summaryLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(14.dp))

            // Daily Dose Schedule
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daily Schedule Times",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Quick presets or add custom times",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier.testTag("add_schedule_time_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Time")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = scheduleTimes.size == 1,
                    onClick = {
                        scheduleTimes.clear()
                        scheduleTimes.add(ScheduleTimeInput(8, 0))
                    },
                    label = { Text("Once daily") }
                )
                FilterChip(
                    selected = scheduleTimes.size == 2,
                    onClick = {
                        scheduleTimes.clear()
                        scheduleTimes.add(ScheduleTimeInput(8, 0))
                        scheduleTimes.add(ScheduleTimeInput(20, 0))
                    },
                    label = { Text("Twice daily") },
                    modifier = Modifier.testTag("preset_twice_daily_chip")
                )
                FilterChip(
                    selected = scheduleTimes.size == 3,
                    onClick = {
                        scheduleTimes.clear()
                        scheduleTimes.add(ScheduleTimeInput(8, 0))
                        scheduleTimes.add(ScheduleTimeInput(14, 0))
                        scheduleTimes.add(ScheduleTimeInput(20, 0))
                    },
                    label = { Text("3× daily") }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                scheduleTimes.forEachIndexed { idx, slot ->
                    InputChip(
                        selected = true,
                        onClick = {
                            if (scheduleTimes.size > 1) {
                                scheduleTimes.removeAt(idx)
                            }
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        trailingIcon = if (scheduleTimes.size > 1) {
                            {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove time",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = { Text(DateTimeFormatters.formatTime12h(slot.hour, slot.minute)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Randomized Anti-Conditioning Window
            val jitterMinutes = jitterSlider.roundToInt().coerceIn(5, 30)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Randomized Window: ±$jitterMinutes min",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    val sampleTime = scheduleTimes.firstOrNull() ?: ScheduleTimeInput(7, 0)
                    val sampleBase = DateTimeFormatters.formatTime12h(sampleTime.hour, sampleTime.minute)
                    val sampleWindow = DateTimeFormatters.formatWindowRange(
                        sampleTime.hour,
                        sampleTime.minute,
                        jitterMinutes
                    )
                    Text(
                        text = "Prevents alert conditioning: your $sampleBase reminder fires at a fresh random minute between $sampleWindow.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Slider(
                        value = jitterSlider,
                        onValueChange = { jitterSlider = it },
                        valueRange = 5f..30f,
                        steps = 24,
                        modifier = Modifier.testTag("jitter_window_slider")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        JitterPresets.forEach { preset ->
                            FilterChip(
                                selected = jitterMinutes == preset,
                                onClick = { jitterSlider = preset.toFloat() },
                                label = { Text("±${preset}m") }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(14.dp))

            // Supply & Recurring Refill Alerts
            Text(
                text = if (isPuffBased) "Inhaler Puff Counter & Refill Alerts" else "Supply & Recurring Refill Alerts",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = remainingSupplyText,
                    onValueChange = { remainingSupplyText = it },
                    label = { Text(if (isPuffBased) "Puffs Left on Counter" else "Current Supply") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = lowThresholdText,
                    onValueChange = { lowThresholdText = it },
                    label = { Text(if (isPuffBased) "Alert At ≤ Puffs" else "Alert At ≤") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = supplyUnitsPerDoseText,
                    onValueChange = { supplyUnitsPerDoseText = it },
                    label = { Text(if (isPuffBased) "Puffs Per Dose" else "Used Per Dose") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = supplyUnitLabel,
                    onValueChange = { supplyUnitLabel = it },
                    label = { Text("Supply Label") },
                    placeholder = { Text(if (isPuffBased) "puffs" else "pills, mL") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Repeat refill reminder until refilled",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RefillCadenceOptions.forEach { (days, label) ->
                    FilterChip(
                        selected = refillCadenceDays == days,
                        onClick = { refillCadenceDays = days },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = instructions,
                onValueChange = { instructions = it },
                label = { Text("Notes / Instructions (optional)") },
                placeholder = { Text("e.g., Take with food and a glass of water") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            if (errorText != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = errorText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val parsedDose = doseAmountText.trim().toDoubleOrNull()
                    if (trimmedName.isEmpty()) {
                        errorText = "Please enter a medication name."
                        return@Button
                    }
                    if (parsedDose == null || parsedDose <= 0.0) {
                        errorText = "Please enter a valid positive dose amount."
                        return@Button
                    }
                    val parsedMaxDose = if (hasDoseRange) {
                        val candidate = maxDoseAmountText.trim().toDoubleOrNull()
                        if (candidate == null || candidate <= parsedDose) {
                            errorText = "Max dose must be greater than min dose."
                            return@Button
                        }
                        candidate
                    } else {
                        null
                    }
                    if (scheduleTimes.isEmpty()) {
                        errorText = "Please add at least one scheduled dose time."
                        return@Button
                    }
                    val parsedStrength = if (strengthPerUnitText.trim().isNotEmpty()) {
                        val candidate = strengthPerUnitText.trim().toDoubleOrNull()
                        if (candidate == null || candidate <= 0.0) {
                            errorText = "Enter a valid positive strength per unit (or leave blank)."
                            return@Button
                        }
                        candidate
                    } else {
                        null
                    }
                    val resolvedDoseUnit = doseUnit.trim().ifBlank { "tablets" }
                    val resolvedSupplyLabel = supplyUnitLabel.trim().ifBlank { "tablets" }
                    val manualSupplyPerDose = supplyUnitsPerDoseText.trim().toDoubleOrNull()?.coerceAtLeast(0.05) ?: 1.0
                    val supplyRemaining = remainingSupplyText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 30.0
                    val lowThreshold = lowThresholdText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 7.0

                    val draftEntity = (existing?.medication ?: MedicationEntity(
                        name = trimmedName,
                        doseAmount = parsedDose
                    )).copy(
                        name = trimmedName,
                        form = form,
                        doseAmount = parsedDose,
                        maxDoseAmount = parsedMaxDose,
                        doseUnit = resolvedDoseUnit,
                        strengthPerUnit = parsedStrength,
                        allowHalfSteps = allowHalfSteps,
                        isAsNeeded = isAsNeeded,
                        conditionKeysCsv = ConditionTagResolver.encodeConditionKeys(selectedConditionKeys),
                        medicationRole = medicationRole,
                        supplyUnitsPerDose = manualSupplyPerDose,
                        supplyUnitLabel = resolvedSupplyLabel,
                        jitterMinutes = jitterMinutes,
                        remainingSupply = supplyRemaining,
                        lowSupplyThreshold = lowThreshold,
                        refillCadenceDays = refillCadenceDays,
                        instructions = instructions.trim(),
                        isActive = true
                    )
                    val syncedBaseSupply = DoseSupplyCalculator.calculateSupplyDeduction(draftEntity, parsedDose)
                        .coerceAtLeast(0.05)
                    val entity = draftEntity.copy(supplyUnitsPerDose = syncedBaseSupply)
                    onSave(entity, scheduleTimes.toList())
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_medication_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = if (existing == null) "Save Medication" else "Save Changes",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    if (showTimePicker) {
        TimePickerDialogWrapper(
            initialHour = 8,
            initialMinute = 0,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                val newSlot = ScheduleTimeInput(hour, minute)
                if (scheduleTimes.none { it.hour == hour && it.minute == minute }) {
                    scheduleTimes.add(newSlot)
                    scheduleTimes.sortWith(compareBy<ScheduleTimeInput> { it.hour }.thenBy { it.minute })
                }
                showTimePicker = false
            }
        )
    }

    if (showCreateConditionDialog) {
        ConditionEditorDialog(
            existing = null,
            onDismiss = { showCreateConditionDialog = false },
            onSave = { _, condName, responses, triggers ->
                onCreateCondition(condName, responses, triggers) { created ->
                    selectedConditionKeys = selectedConditionKeys + created.stableKey
                }
                showCreateConditionDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialogWrapper(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Time", style = MaterialTheme.typography.headlineSmall) },
        text = { TimePicker(state = state) },
        confirmButton = {
            Button(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
