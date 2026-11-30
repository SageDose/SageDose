package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CheckInPromptConfig
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DoseCheckInTags
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationWithSchedules
import com.example.widget.WidgetDoseMath
import com.example.ui.state.PendingDoubleDoseWarning
import com.example.ui.state.TodayDoseItem
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import com.example.util.RefillForecast
import kotlin.math.abs

/**
 * Opened directly when tapping "Take..." from a notification on a variable-dose / half-step medication,
 * ensuring the exact dose and exact supply deduction are always recorded with condition-tailored tags.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickDosePickerDialog(
    item: TodayDoseItem,
    promptConfig: CheckInPromptConfig,
    onDismiss: () -> Unit,
    onTakeAmount: (Double, List<String>, List<String>) -> Unit,
    onOpenDelay: () -> Unit,
    onSkip: () -> Unit
) {
    val med = item.medication
    val quickSteps = remember(med) { DoseSupplyCalculator.generateQuickDoseSteps(med) }
    var customText by remember { mutableStateOf("") }
    var selectedResponses by remember { mutableStateOf(setOf<String>()) }
    var selectedTriggers by remember { mutableStateOf(setOf<String>()) }
    val parsedCustom = customText.toDoubleOrNull()?.takeIf { it > 0.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Log ${med.name}")
                Text(
                    text = "${item.scheduledTimeLabel} • ${
                        DateTimeFormatters.formatDoseRange(
                            med.doseAmount,
                            med.maxDoseAmount,
                            med.doseUnit,
                            med.isAsNeeded
                        )
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Tap the exact amount you took:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                quickSteps.chunked(2).forEach { rowSteps ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSteps.forEach { opt ->
                            val rawAmt = DateTimeFormatters.formatAmount(opt.amount).replace(",", "")
                            Button(
                                onClick = {
                                    onTakeAmount(
                                        opt.amount,
                                        selectedResponses.toList(),
                                        selectedTriggers.toList()
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (opt.supplySubtitle != null) 54.dp else 48.dp)
                                    .testTag("quick_picker_opt_$rawAmt"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = opt.primaryLabel,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                    if (opt.supplySubtitle != null) {
                                        Text(
                                            text = opt.supplySubtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { customText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Custom (${med.doseUnit})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_picker_custom_input")
                    )
                    Button(
                        onClick = {
                            parsedCustom?.let {
                                onTakeAmount(it, selectedResponses.toList(), selectedTriggers.toList())
                            }
                        },
                        enabled = parsedCustom != null,
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("quick_picker_custom_confirm"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Log custom amount")
                    }
                }

                if (parsedCustom != null) {
                    val deduct = DoseSupplyCalculator.calculateSupplyDeduction(med, parsedCustom)
                    Text(
                        text = "Will deduct ${DateTimeFormatters.formatAmount(deduct)} ${med.supplyUnitLabel} from supply.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = "Optional quick tag (${promptConfig.conditionNames.joinToString(" + ").ifBlank { "Check-in" }})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    promptConfig.responseTags.take(5).forEach { tag ->
                        val isSelected = tag in selectedResponses
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedResponses = if (isSelected) selectedResponses - tag else selectedResponses + tag
                            },
                            label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (promptConfig.triggerTags.isNotEmpty()) {
                    Text(
                        text = "Possible Trigger",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        promptConfig.triggerTags.take(5).forEach { trigger ->
                            val isSelected = trigger in selectedTriggers
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedTriggers = if (isSelected) selectedTriggers - trigger else selectedTriggers + trigger
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ),
                                label = { Text(trigger, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenDelay,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quick_picker_delay_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delay")
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("quick_picker_skip_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (med.isAsNeeded) "Not Needed" else "Skip")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

/**
 * Calm double-dose protection dialog triggered when logging another dose of the same medication
 * within the user's configured safety guard window.
 */
@Composable
fun DoubleDoseWarningDialog(
    warning: PendingDoubleDoseWarning,
    guardMinutes: Int,
    onDismiss: () -> Unit,
    onConfirmAnyway: () -> Unit
) {
    val elapsed = DateTimeFormatters.formatElapsedSince(warning.lastTakenMillis)
    val lastTime = DateTimeFormatters.formatTimestampTime(warning.lastTakenMillis)
    val proposedLabel = DateTimeFormatters.formatDose(warning.proposedDoseAmount, warning.medication.doseUnit)
    val hoursText = if (guardMinutes % 60 == 0) "${guardMinutes / 60}h" else "${guardMinutes}m"

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.HealthAndSafety,
                contentDescription = "Double-dose safety check",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("Double-Dose Check") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "You already logged ${warning.lastTakenDoseLabel} of ${warning.medication.name} $elapsed (at $lastTime).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Your $hoursText double-dose guard is active. If this is an intentional split dose, rescue puff, or booster ($proposedLabel), you can still log it below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmAnyway,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier.testTag("double_dose_confirm_button")
            ) {
                Text("Log Anyway")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("double_dose_cancel_button")
            ) {
                Text("Cancel — Already Took It")
            }
        }
    )
}

/**
 * 1-tap Bottle / Inhaler Puff Counter Check (Reconcile) dialog so users can enter the exact count
 * on hand without doing mental subtraction against the tracked count.
 */
@Composable
fun ReconcileSupplyDialog(
    medication: MedicationEntity,
    forecast: RefillForecast?,
    onDismiss: () -> Unit,
    onConfirmExactCount: (Double) -> Unit
) {
    val isPuffBased = ConditionTagResolver.isPuffBasedSupply(medication)
    var countText by remember { mutableStateOf(DateTimeFormatters.formatAmount(medication.remainingSupply).replace(",", "")) }
    val parsed = countText.toDoubleOrNull()?.takeIf { it >= 0.0 }
    val delta = parsed?.let { DoseSupplyCalculator.roundSupply(it - medication.remainingSupply) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Inventory2,
                contentDescription = if (isPuffBased) "Inhaler puff counter check" else "Bottle count check",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                if (isPuffBased) {
                    "Puff Counter Check • ${medication.name}"
                } else {
                    "Count Check • ${medication.name}"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPuffBased) {
                        "Tracked right now: ${DateTimeFormatters.formatAmount(medication.remainingSupply)} ${medication.supplyUnitLabel}. Enter the actual number shown on your inhaler counter:"
                    } else {
                        "Tracked right now: ${DateTimeFormatters.formatAmount(medication.remainingSupply)} ${medication.supplyUnitLabel}. Enter the actual count in your bottle:"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = countText,
                    onValueChange = { countText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = {
                        Text(
                            if (isPuffBased) {
                                "Actual ${medication.supplyUnitLabel} on inhaler counter"
                            } else {
                                "Actual ${medication.supplyUnitLabel} in bottle"
                            }
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reconcile_count_input")
                )
                if (parsed != null && delta != null) {
                    val deltaText = when {
                        abs(delta) < 0.01 -> "Matches tracked supply exactly"
                        delta > 0 -> "+${DateTimeFormatters.formatAmount(delta)} ${medication.supplyUnitLabel} above tracked count"
                        else -> "${DateTimeFormatters.formatAmount(delta)} ${medication.supplyUnitLabel} from tracked count"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = deltaText,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (forecast != null && forecast.typicalDailyBurn > 0.0) {
                                val updatedTypicalDays = kotlin.math.floor(parsed / forecast.typicalDailyBurn).toInt().coerceAtLeast(0)
                                val updatedMaxDays = kotlin.math.floor(parsed / forecast.maxDailyBurn).toInt().coerceAtLeast(0)
                                val daysLine = if (forecast.hasDistinctMaxRange && updatedMaxDays < updatedTypicalDays) {
                                    "Updated forecast: ~${updatedTypicalDays}d typical • ~${updatedMaxDays}d at max"
                                } else {
                                    "Updated forecast: ~${updatedTypicalDays}d remaining"
                                }
                                Text(
                                    text = daysLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirmExactCount) },
                enabled = parsed != null,
                modifier = Modifier.testTag("reconcile_count_save_button")
            ) {
                Text("Update Count")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Quick 2-tap Unscheduled Rescue / PRN / Extra Booster dose dialog launched directly from Today.
 * Dynamically adapts its check-in response & trigger chips to the chosen medication's conditions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtraBoosterDoseDialog(
    medications: List<MedicationWithSchedules>,
    conditionProfiles: List<ConditionProfileEntity>,
    onDismiss: () -> Unit,
    onConfirmBooster: (MedicationEntity, Double, List<String>, List<String>, String) -> Unit
) {
    if (medications.isEmpty()) {
        onDismiss()
        return
    }
    val defaultMed = remember(medications) {
        medications.firstOrNull { it.medication.medicationRole == MedicationRole.RESCUE }?.medication
            ?: medications.firstOrNull { it.medication.isAsNeeded }?.medication
            ?: medications.first().medication
    }
    var selectedMedId by remember { mutableStateOf(defaultMed.id) }
    val selectedMed = medications.firstOrNull { it.medication.id == selectedMedId }?.medication ?: defaultMed
    val quickSteps = remember(selectedMed) { DoseSupplyCalculator.generateQuickDoseSteps(selectedMed) }
    val promptConfig = remember(selectedMed, conditionProfiles) {
        ConditionTagResolver.resolveCheckInPrompt(selectedMed, conditionProfiles)
    }

    var amountText by remember(selectedMed.id) {
        val defaultAmt = quickSteps.firstOrNull()?.amount ?: selectedMed.doseAmount
        mutableStateOf(DateTimeFormatters.formatAmount(defaultAmt).replace(",", ""))
    }
    var selectedResponses by remember(selectedMed.id) { mutableStateOf(setOf<String>()) }
    var selectedTriggers by remember(selectedMed.id) { mutableStateOf(setOf<String>()) }
    var note by remember { mutableStateOf("") }

    val parsedAmount = amountText.toDoubleOrNull()?.takeIf { it > 0.0 }
    val supplyDeduction = parsedAmount?.let { DoseSupplyCalculator.calculateSupplyDeduction(selectedMed, it) }
    val isRescue = selectedMed.medicationRole == MedicationRole.RESCUE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(if (isRescue) "Log Rescue / As-Needed Dose" else "Log Extra / As-Needed Dose")
                if (promptConfig.conditionNames.isNotEmpty()) {
                    Text(
                        text = promptConfig.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (medications.size > 1) {
                    Text("Medication", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        medications.forEach { item ->
                            val med = item.medication
                            val roleTag = med.medicationRole.badgeLabel?.let { " ($it)" } ?: ""
                            FilterChip(
                                selected = med.id == selectedMed.id,
                                onClick = { selectedMedId = med.id },
                                label = { Text("${med.name}$roleTag") }
                            )
                        }
                    }
                } else {
                    Text(
                        text = selectedMed.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text("Quick Dose Amount", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickSteps.forEach { step ->
                        val raw = DateTimeFormatters.formatAmount(step.amount).replace(",", "")
                        val label = if (step.supplySubtitle != null) {
                            "${step.primaryLabel} (${step.supplySubtitle})"
                        } else {
                            step.primaryLabel
                        }
                        FilterChip(
                            selected = amountText == raw,
                            onClick = { amountText = raw },
                            label = { Text(label) },
                            modifier = Modifier.testTag("booster_step_$raw")
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Dose (${selectedMed.doseUnit})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("booster_amount_input")
                )

                if (supplyDeduction != null) {
                    Text(
                        text = "Deducts ${DateTimeFormatters.formatAmount(supplyDeduction)} ${selectedMed.supplyUnitLabel} from supply & updates your burn rate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text("Response / Relief Tags", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    promptConfig.responseTags.forEach { tag ->
                        val chosen = tag in selectedResponses
                        FilterChip(
                            selected = chosen,
                            onClick = {
                                selectedResponses = if (chosen) selectedResponses - tag else selectedResponses + tag
                            },
                            label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (promptConfig.triggerTags.isNotEmpty()) {
                    Text(
                        text = "Possible Triggers",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        promptConfig.triggerTags.forEach { trigger ->
                            val chosen = trigger in selectedTriggers
                            FilterChip(
                                selected = chosen,
                                onClick = {
                                    selectedTriggers = if (chosen) selectedTriggers - trigger else selectedTriggers + trigger
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ),
                                label = { Text(trigger, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    placeholder = {
                        Text(
                            if (isRescue) {
                                "e.g., Before exercise or tight chest"
                            } else {
                                promptConfig.notePlaceholder
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    parsedAmount?.let {
                        onConfirmBooster(
                            selectedMed,
                            it,
                            selectedResponses.toList(),
                            selectedTriggers.toList(),
                            note
                        )
                    }
                },
                enabled = parsedAmount != null,
                modifier = Modifier.testTag("confirm_booster_dose_button")
            ) {
                Text(if (isRescue) "Log Rescue Dose" else "Log Dose")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Dynamic condition-aware Check-In dialog for any logged dose on Today or History.
 * Shows tailored Response tags + optional Triggers section + inline custom tag creation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoseCheckInDialog(
    log: IntakeLogEntity,
    medicationName: String,
    promptConfig: CheckInPromptConfig,
    medication: MedicationEntity? = null,
    onSaveCustomTagToCondition: ((stableKey: String, tag: String, isTrigger: Boolean) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSaveCheckIn: (responseTags: List<String>, triggerTags: List<String>, note: String, modifiedDoseAmount: Double?) -> Unit
) {
    var selectedResponses by remember(log.id) {
        mutableStateOf(DoseCheckInTags.parse(log.feelTagsCsv).toSet())
    }
    var selectedTriggers by remember(log.id) {
        mutableStateOf(DoseCheckInTags.parse(log.triggerTagsCsv).toSet())
    }
    var note by remember(log.id) { mutableStateOf(log.note) }
    var doseInputText by remember(log.id) {
        mutableStateOf(DateTimeFormatters.formatAmount(log.doseAmountSnapshot).replace(",", ""))
    }
    val parsedDose = doseInputText.toDoubleOrNull()?.takeIf { it > 0.0 }
    val doseWasModified = log.status == IntakeStatus.TAKEN &&
        parsedDose != null &&
        abs(parsedDose - log.doseAmountSnapshot) > 0.001

    var showCustomTagRow by remember { mutableStateOf(false) }
    var customTagInput by remember { mutableStateOf("") }
    var customTagIsTrigger by remember { mutableStateOf(false) }
    var saveToCondition by remember { mutableStateOf(true) }

    // Preserve any previously logged tags even if the user later removed them from condition defaults
    val displayResponseTags = remember(promptConfig.responseTags, selectedResponses) {
        (promptConfig.responseTags + selectedResponses).distinct()
    }
    val displayTriggerTags = remember(promptConfig.triggerTags, selectedTriggers) {
        (promptConfig.triggerTags + selectedTriggers).distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text("How did this dose work?")
                Text(
                    text = "$medicationName • ${DateTimeFormatters.formatDose(parsedDose ?: log.doseAmountSnapshot, log.doseUnitSnapshot)} at ${DateTimeFormatters.formatTimestampTime(log.actualTimestampMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = promptConfig.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (log.status == IntakeStatus.TAKEN) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Logged Dose (${log.doseUnitSnapshot})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        val current = parsedDose ?: log.doseAmountSnapshot
                                        val next = if (medication != null) {
                                            WidgetDoseMath.stepDown(medication, current)
                                        } else {
                                            DoseSupplyCalculator.roundSupply((current - 0.5).coerceAtLeast(0.25))
                                        }
                                        doseInputText = DateTimeFormatters.formatAmount(next).replace(",", "")
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("checkin_dose_minus")
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease logged dose")
                                }
                                OutlinedTextField(
                                    value = doseInputText,
                                    onValueChange = { raw ->
                                        doseInputText = raw.filter { c -> c.isDigit() || c == '.' }
                                    },
                                    singleLine = true,
                                    suffix = { Text(log.doseUnitSnapshot) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("checkin_dose_input")
                                )
                                FilledTonalIconButton(
                                    onClick = {
                                        val current = parsedDose ?: log.doseAmountSnapshot
                                        val next = if (medication != null) {
                                            WidgetDoseMath.stepUp(medication, current)
                                        } else {
                                            DoseSupplyCalculator.roundSupply(current + 0.5)
                                        }
                                        doseInputText = DateTimeFormatters.formatAmount(next).replace(",", "")
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("checkin_dose_plus")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase logged dose")
                                }
                            }
                            if (doseWasModified && medication != null && parsedDose != null) {
                                val newDeduct = DoseSupplyCalculator.calculateSupplyDeduction(medication, parsedDose)
                                Text(
                                    text = "Supply will adjust to -${DateTimeFormatters.formatAmount(newDeduct)} ${medication.supplyUnitLabel} for this dose.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Effect & Side Effects",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    displayResponseTags.forEach { tag ->
                        val chosen = tag in selectedResponses
                        FilterChip(
                            selected = chosen,
                            onClick = {
                                selectedResponses = if (chosen) selectedResponses - tag else selectedResponses + tag
                            },
                            label = { Text(tag) },
                            modifier = Modifier.testTag("checkin_tag_${tag.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                if (displayTriggerTags.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Text(
                        text = "Possible Triggers",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        displayTriggerTags.forEach { trigger ->
                            val chosen = trigger in selectedTriggers
                            FilterChip(
                                selected = chosen,
                                onClick = {
                                    selectedTriggers = if (chosen) selectedTriggers - trigger else selectedTriggers + trigger
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ),
                                label = { Text(trigger) },
                                modifier = Modifier.testTag("checkin_trigger_${trigger.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }

                // Inline "+ Add custom tag" row
                if (!showCustomTagRow) {
                    TextButton(
                        onClick = { showCustomTagRow = true },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("checkin_add_custom_tag_toggle")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add custom tag")
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = !customTagIsTrigger,
                                    onClick = { customTagIsTrigger = false },
                                    label = { Text("Response") }
                                )
                                FilterChip(
                                    selected = customTagIsTrigger,
                                    onClick = { customTagIsTrigger = true },
                                    label = { Text("Trigger") }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customTagInput,
                                    onValueChange = { customTagInput = it },
                                    label = { Text(if (customTagIsTrigger) "New trigger" else "New response") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("checkin_custom_tag_input"),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                FilledTonalIconButton(
                                    onClick = {
                                        val cleaned = customTagInput.trim().replace(",", " ")
                                        if (cleaned.isNotEmpty()) {
                                            if (customTagIsTrigger) {
                                                selectedTriggers = selectedTriggers + cleaned
                                            } else {
                                                selectedResponses = selectedResponses + cleaned
                                            }
                                            val targetKey = promptConfig.primaryConditionKey
                                            if (saveToCondition && targetKey != null && onSaveCustomTagToCondition != null) {
                                                onSaveCustomTagToCondition(targetKey, cleaned, customTagIsTrigger)
                                            }
                                            customTagInput = ""
                                            showCustomTagRow = false
                                        }
                                    },
                                    enabled = customTagInput.trim().isNotEmpty(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("checkin_custom_tag_confirm")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add custom tag")
                                }
                            }
                            if (promptConfig.primaryConditionKey != null && onSaveCustomTagToCondition != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = saveToCondition,
                                        onCheckedChange = { saveToCondition = it }
                                    )
                                    Text(
                                        text = "Save tag to ${promptConfig.conditionNames.firstOrNull() ?: "General"} for future check-ins",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Quick note (optional)") },
                    placeholder = { Text(promptConfig.notePlaceholder) },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkin_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveCheckIn(
                        selectedResponses.toList(),
                        selectedTriggers.toList(),
                        note,
                        if (doseWasModified) parsedDose else null
                    )
                },
                modifier = Modifier.testTag("save_checkin_button")
            ) {
                Text(if (doseWasModified) "Save Changes" else "Save Check-In")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
