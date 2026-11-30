package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationWithSchedules
import com.example.export.ParsedBackupPreview
import com.example.export.ReportFormat
import com.example.export.ReportRange
import com.example.ui.state.TodayDoseItem
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator

@Composable
fun AdjustDosageDialog(
    medication: MedicationEntity,
    onDismiss: () -> Unit,
    onConfirm: (
        newAmount: Double,
        newMaxAmount: Double?,
        newUnit: String,
        newStrengthPerUnit: Double?,
        newAllowHalfSteps: Boolean,
        newSupplyPerDose: Double?,
        reason: String
    ) -> Unit
) {
    var newAmountText by remember(medication) {
        mutableStateOf(DateTimeFormatters.formatAmount(medication.doseAmount).replace(",", ""))
    }
    var newMaxAmountText by remember(medication) {
        mutableStateOf(
            medication.maxDoseAmount?.let { DateTimeFormatters.formatAmount(it).replace(",", "") } ?: ""
        )
    }
    var newUnit by remember(medication) { mutableStateOf(medication.doseUnit) }
    var newStrengthText by remember(medication) {
        mutableStateOf(
            medication.strengthPerUnit?.let { DateTimeFormatters.formatAmount(it).replace(",", "") } ?: ""
        )
    }
    var newAllowHalfSteps by remember(medication) { mutableStateOf(medication.allowHalfSteps) }
    var newSupplyPerDoseText by remember(medication) {
        mutableStateOf(DateTimeFormatters.formatAmount(medication.supplyUnitsPerDose).replace(",", ""))
    }
    var reason by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val showStrength = DoseSupplyCalculator.usesStrengthConversion(newUnit, medication.supplyUnitLabel) ||
        newStrengthText.isNotBlank()
    val singularSupply = DoseSupplyCalculator.shortSupplyUnit(1.0, medication.supplyUnitLabel)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.meds_adjust_dosage),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = medication.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Current dose: ${
                                DateTimeFormatters.formatDoseRange(
                                    medication.doseAmount,
                                    medication.maxDoseAmount,
                                    medication.doseUnit,
                                    medication.isAsNeeded
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "Past intake logs keep their original recorded dosage. This change is logged in your Doctor Report history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newAmountText,
                        onValueChange = { newAmountText = it; error = null },
                        label = { Text("Min / Dose") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adjust_dosage_amount_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = newMaxAmountText,
                        onValueChange = { newMaxAmountText = it; error = null },
                        label = { Text("Max (opt)") },
                        placeholder = { Text("e.g. 2") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.95f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = newUnit,
                        onValueChange = { newUnit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.75f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                if (showStrength) {
                    OutlinedTextField(
                        value = newStrengthText,
                        onValueChange = { newStrengthText = it; error = null },
                        label = { Text("Strength per $singularSupply ($newUnit)") },
                        placeholder = { Text("e.g., 10") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                } else {
                    OutlinedTextField(
                        value = newSupplyPerDoseText,
                        onValueChange = { newSupplyPerDoseText = it },
                        label = { Text("Supply units per base dose (${medication.supplyUnitLabel})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Allow half-$singularSupply / half-step increments",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = newAllowHalfSteps,
                        onCheckedChange = { newAllowHalfSteps = it }
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Doctor Note (optional)") },
                    placeholder = { Text("e.g., Adjusted after bloodwork") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = newAmountText.trim().toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        error = "Enter a valid positive dose amount."
                        return@Button
                    }
                    val parsedMax = if (newMaxAmountText.trim().isNotEmpty()) {
                        val candidate = newMaxAmountText.trim().toDoubleOrNull()
                        if (candidate == null || candidate <= parsed) {
                            error = "Max dose must be greater than min dose (or leave blank)."
                            return@Button
                        }
                        candidate
                    } else {
                        null
                    }
                    val parsedStrength = if (newStrengthText.trim().isNotEmpty()) {
                        val candidate = newStrengthText.trim().toDoubleOrNull()
                        if (candidate == null || candidate <= 0.0) {
                            error = "Enter a valid positive strength per unit."
                            return@Button
                        }
                        candidate
                    } else {
                        null
                    }
                    val parsedPerDose = if (parsedStrength != null) {
                        null
                    } else {
                        newSupplyPerDoseText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
                    }
                    onConfirm(
                        parsed,
                        parsedMax,
                        newUnit.trim().ifBlank { medication.doseUnit },
                        parsedStrength,
                        newAllowHalfSteps,
                        parsedPerDose,
                        reason
                    )
                },
                modifier = Modifier.testTag("confirm_adjust_dosage_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickRefillDialog(
    medication: MedicationEntity,
    onDismiss: () -> Unit,
    onConfirm: (addedAmount: Double) -> Unit
) {
    val isPuffBased = ConditionTagResolver.isPuffBasedSupply(medication)
    var addedText by remember(medication.id) { mutableStateOf(if (isPuffBased) "200" else "30") }
    var error by remember { mutableStateOf<String?>(null) }
    val presets = if (isPuffBased) listOf(60, 120, 200, 300) else listOf(15, 30, 60, 90)
    val previewAdd = addedText.trim().toDoubleOrNull() ?: 0.0
    val resulting = (medication.remainingSupply + previewAdd).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (isPuffBased) "Log New Inhaler / Refill" else stringResource(R.string.meds_log_refill),
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${medication.name} currently has ${DateTimeFormatters.formatAmount(medication.remainingSupply)} ${medication.supplyUnitLabel} left.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { qty ->
                        FilterChip(
                            selected = addedText == qty.toString(),
                            onClick = { addedText = qty.toString(); error = null },
                            label = { Text("+$qty") }
                        )
                    }
                }
                OutlinedTextField(
                    value = addedText,
                    onValueChange = { addedText = it; error = null },
                    label = { Text("Amount Added (${medication.supplyUnitLabel})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("refill_amount_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                Text(
                    text = "New total: ${DateTimeFormatters.formatAmount(resulting)} ${medication.supplyUnitLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = addedText.trim().toDoubleOrNull()
                    if (qty == null || qty <= 0.0) {
                        error = "Enter a positive refill quantity."
                        return@Button
                    }
                    onConfirm(qty)
                },
                modifier = Modifier.testTag("confirm_refill_button")
            ) {
                Text("Add Refill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportReportDialog(
    conditionProfiles: List<ConditionProfileEntity>,
    activeConditionKeys: Set<String>,
    initialConditionKey: String? = null,
    onDismiss: () -> Unit,
    onSaveToFiles: (ReportRange, ReportFormat, String?) -> Unit,
    onShareReport: (ReportRange, ReportFormat, String?) -> Unit
) {
    var selectedRange by remember { mutableStateOf(ReportRange.LAST_30_DAYS) }
    var selectedFormat by remember { mutableStateOf(ReportFormat.PDF) }
    var selectedConditionKey by remember(initialConditionKey) { mutableStateOf(initialConditionKey) }
    val availableConditions = remember(conditionProfiles, activeConditionKeys) {
        if (activeConditionKeys.isEmpty()) {
            conditionProfiles
        } else {
            conditionProfiles.filter { it.stableKey in activeConditionKeys }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(stringResource(R.string.history_export_report), style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Includes adherence rate, active medications, check-in responses & triggers, dosage adjustment log, and chronological intake records.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (availableConditions.isNotEmpty()) {
                    Text(
                        text = "Condition Scope",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedConditionKey == null,
                            onClick = { selectedConditionKey = null },
                            label = { Text("All Conditions") },
                            modifier = Modifier.testTag("export_condition_all")
                        )
                        availableConditions.forEach { profile ->
                            FilterChip(
                                selected = selectedConditionKey == profile.stableKey,
                                onClick = { selectedConditionKey = profile.stableKey },
                                label = { Text(profile.name) },
                                modifier = Modifier.testTag("export_condition_${profile.stableKey}")
                            )
                        }
                    }
                }

                Text(
                    text = "Timeframe",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ReportRange.entries.forEach { range ->
                        FilterChip(
                            selected = selectedRange == range,
                            onClick = { selectedRange = range },
                            label = { Text(range.label) }
                        )
                    }
                }

                Text(
                    text = "Format",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportFormat.entries.forEach { format ->
                        FilterChip(
                            selected = selectedFormat == format,
                            onClick = { selectedFormat = format },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (format == ReportFormat.PDF) {
                                        Icons.Rounded.Description
                                    } else {
                                        Icons.Rounded.TableChart
                                    },
                                    contentDescription = null
                                )
                            },
                            label = { Text(format.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSaveToFiles(selectedRange, selectedFormat, selectedConditionKey) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_file_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                    Button(
                        onClick = { onShareReport(selectedRange, selectedFormat, selectedConditionKey) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_share_report_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
fun ImportBackupConfirmDialog(
    preview: ParsedBackupPreview,
    onDismiss: () -> Unit,
    onConfirmRestore: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text("Restore SageDose Backup?", style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Backup created on ${DateTimeFormatters.formatTimestampDateTime(preview.exportedAtMillis)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("• ${preview.medicationCount} medications", style = MaterialTheme.typography.bodySmall)
                        Text("• ${preview.scheduleCount} daily schedules", style = MaterialTheme.typography.bodySmall)
                        Text("• ${preview.intakeLogCount} intake logs", style = MaterialTheme.typography.bodySmall)
                        Text("• ${preview.dosageAdjustmentCount} dosage adjustments", style = MaterialTheme.typography.bodySmall)
                        if (preview.conditionProfileCount > 0) {
                            Text("• ${preview.conditionProfileCount} condition profiles", style = MaterialTheme.typography.bodySmall)
                        }
                        if (preview.restoredPreferences != null) {
                            Text("• Appearance, palette & reminder preferences", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text(
                    text = if (preview.restoredPreferences != null) {
                        "Restoring replaces current local records and app preferences on this device, then re-arms your randomized reminders."
                    } else {
                        "Restoring replaces current local records on this device and re-arms your randomized reminders."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmRestore,
                modifier = Modifier.testTag("confirm_import_backup_button")
            ) {
                Text("Restore Data")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun DeleteMedicationConfirmDialog(
    medication: MedicationEntity,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Remove ${medication.name}?", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Text(
                text = "This removes its schedule, upcoming randomized reminders, and history logs from this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_delete_medication_button")
            ) {
                Text("Remove")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogRetroactiveDoseDialog(
    targetDateIso: String,
    medications: List<MedicationWithSchedules>,
    initialMedicationId: Long?,
    onDismiss: () -> Unit,
    onConfirm: (
        medication: MedicationEntity,
        scheduleId: Long?,
        scheduledHour: Int,
        scheduledMinute: Int,
        actualHour: Int,
        actualMinute: Int,
        status: IntakeStatus,
        actualDoseAmount: Double,
        deductSupply: Boolean,
        note: String
    ) -> Unit
) {
    val initialMed = medications.firstOrNull { it.medication.id == initialMedicationId } ?: medications.firstOrNull()
    if (initialMed == null) {
        onDismiss()
        return
    }

    var selectedMedWithSchedules by remember(medications, initialMedicationId) { mutableStateOf(initialMed) }
    val sortedSchedules = remember(selectedMedWithSchedules) {
        selectedMedWithSchedules.schedules
            .filter { it.isEnabled }
            .sortedWith(compareBy({ it.hour }, { it.minute }))
    }

    var selectedScheduleId by remember(selectedMedWithSchedules) {
        mutableStateOf<Long?>(sortedSchedules.firstOrNull()?.id)
    }
    var timeHour by remember(selectedMedWithSchedules) {
        mutableIntStateOf(sortedSchedules.firstOrNull()?.hour ?: 20)
    }
    var timeMinute by remember(selectedMedWithSchedules) {
        mutableIntStateOf(sortedSchedules.firstOrNull()?.minute ?: 0)
    }
    var doseAmountText by remember(selectedMedWithSchedules) {
        mutableStateOf(
            DateTimeFormatters.formatAmount(selectedMedWithSchedules.medication.doseAmount).replace(",", "")
        )
    }
    var status by remember { mutableStateOf(IntakeStatus.TAKEN) }
    var deductSupply by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }

    val med = selectedMedWithSchedules.medication
    val hasRange = med.maxDoseAmount != null && med.maxDoseAmount > med.doseAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text("Log Missed Entry", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = DateTimeFormatters.formatIsoDateLong(targetDateIso),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Medication",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    medications.forEach { item ->
                        FilterChip(
                            selected = item.medication.id == med.id,
                            onClick = {
                                selectedMedWithSchedules = item
                                error = null
                            },
                            label = { Text(item.medication.name) }
                        )
                    }
                }

                if (sortedSchedules.isNotEmpty()) {
                    Text(
                        text = "Scheduled Slot",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sortedSchedules.forEach { slot ->
                            FilterChip(
                                selected = selectedScheduleId == slot.id,
                                onClick = {
                                    selectedScheduleId = slot.id
                                    timeHour = slot.hour
                                    timeMinute = slot.minute
                                },
                                label = { Text(DateTimeFormatters.formatTime12h(slot.hour, slot.minute)) }
                            )
                        }
                        FilterChip(
                            selected = selectedScheduleId == null,
                            onClick = { selectedScheduleId = null },
                            label = { Text("Extra / Custom") }
                        )
                    }
                }

                Text(
                    text = "Status",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = status == IntakeStatus.TAKEN,
                        onClick = { status = IntakeStatus.TAKEN },
                        label = { Text("Taken") },
                        modifier = Modifier.testTag("retro_status_taken")
                    )
                    FilterChip(
                        selected = status == IntakeStatus.SKIPPED,
                        onClick = { status = IntakeStatus.SKIPPED },
                        label = { Text(if (med.isAsNeeded) "Not Needed" else "Skipped") },
                        modifier = Modifier.testTag("retro_status_skipped")
                    )
                }

                if (status == IntakeStatus.TAKEN) {
                    Text(
                        text = "Dose Taken (${med.doseUnit})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val quickSteps = remember(med) { DoseSupplyCalculator.generateQuickDoseSteps(med) }
                    if (quickSteps.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            quickSteps.forEach { opt ->
                                val txt = DateTimeFormatters.formatAmount(opt.amount).replace(",", "")
                                val chipLabel = if (opt.supplySubtitle != null) {
                                    "${opt.primaryLabel} (${opt.supplySubtitle})"
                                } else {
                                    "$txt ${med.doseUnit}"
                                }
                                FilterChip(
                                    selected = doseAmountText == txt,
                                    onClick = { doseAmountText = txt; error = null },
                                    label = { Text(chipLabel) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = doseAmountText,
                        onValueChange = { doseAmountText = it; error = null },
                        label = { Text("Amount (${med.doseUnit})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("retro_dose_amount_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    val previewAmt = doseAmountText.trim().toDoubleOrNull()
                    if (previewAmt != null && previewAmt > 0.0 && deductSupply) {
                        val willDeduct = DoseSupplyCalculator.calculateSupplyDeduction(med, previewAmt)
                        Text(
                            text = "Will deduct ${DoseSupplyCalculator.formatSupplyBadge(willDeduct, med.supplyUnitLabel)} from remaining supply",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showTimePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Time Taken",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        StatusPill(
                            text = DateTimeFormatters.formatTime12h(timeHour, timeMinute),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                if (status == IntakeStatus.TAKEN) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Deduct from current supply",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = deductSupply,
                            onCheckedChange = { deductSupply = it }
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("e.g., Logged after midnight") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedDose = if (status == IntakeStatus.TAKEN) {
                        val candidate = doseAmountText.trim().toDoubleOrNull()
                        if (candidate == null || candidate <= 0.0) {
                            error = "Enter a valid positive dose amount."
                            return@Button
                        }
                        candidate
                    } else {
                        med.doseAmount
                    }
                    val chosenSlot = sortedSchedules.firstOrNull { it.id == selectedScheduleId }
                    onConfirm(
                        med,
                        selectedScheduleId,
                        chosenSlot?.hour ?: timeHour,
                        chosenSlot?.minute ?: timeMinute,
                        timeHour,
                        timeMinute,
                        status,
                        parsedDose,
                        deductSupply,
                        note.ifBlank { "Logged retroactively" }
                    )
                },
                modifier = Modifier.testTag("confirm_retroactive_dose_button")
            ) {
                Text("Save Entry")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showTimePicker) {
        TimePickerDialogWrapper(
            initialHour = timeHour,
            initialMinute = timeMinute,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                timeHour = h
                timeMinute = m
                showTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DelayDoseDialog(
    item: TodayDoseItem,
    onDismiss: () -> Unit,
    onConfirmDelay: (delayMinutes: Int) -> Unit,
    onClearDelay: () -> Unit
) {
    val presets = listOf(15 to "15 min", 30 to "30 min", 60 to "1 hour")
    var selectedMinutes by remember { mutableIntStateOf(15) }
    var useCustom by remember { mutableStateOf(false) }
    var customMinutesText by remember { mutableStateOf("45") }
    var error by remember { mutableStateOf<String?>(null) }

    val now = System.currentTimeMillis()
    val isCurrentlyDelayed = item.schedule.delayedUntilMillis > now

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text("Delay Reminder", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "${item.medication.name} • ${item.scheduledTimeLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Pause the current notification and remind me again after:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (mins, label) ->
                        FilterChip(
                            selected = !useCustom && selectedMinutes == mins,
                            onClick = {
                                useCustom = false
                                selectedMinutes = mins
                                error = null
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag("delay_preset_${mins}m")
                        )
                    }
                    FilterChip(
                        selected = useCustom,
                        onClick = {
                            useCustom = true
                            error = null
                        },
                        label = { Text("Custom") },
                        modifier = Modifier.testTag("delay_preset_custom")
                    )
                }

                if (useCustom) {
                    OutlinedTextField(
                        value = customMinutesText,
                        onValueChange = { customMinutesText = it; error = null },
                        label = { Text("Delay duration (minutes)") },
                        placeholder = { Text("5 to 240") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delay_custom_minutes_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                val effectiveMins = if (useCustom) customMinutesText.trim().toIntOrNull() else selectedMinutes
                if (effectiveMins != null && effectiveMins in 1..360) {
                    val targetTime = DateTimeFormatters.formatTimestampTime(now + effectiveMins * 60_000L)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "New reminder at $targetTime",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (isCurrentlyDelayed) {
                    OutlinedButton(
                        onClick = onClearDelay,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_delay_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Clear Current Delay (${DateTimeFormatters.formatTimestampTime(item.schedule.delayedUntilMillis)})")
                    }
                }

                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = if (useCustom) {
                        val parsed = customMinutesText.trim().toIntOrNull()
                        if (parsed == null || parsed !in 5..240) {
                            error = "Enter a delay between 5 and 240 minutes."
                            return@Button
                        }
                        parsed
                    } else {
                        selectedMinutes
                    }
                    onConfirmDelay(mins)
                },
                modifier = Modifier.testTag("confirm_delay_dose_button")
            ) {
                Text("Delay Dose")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomDoseDialog(
    medication: MedicationEntity,
    onDismiss: () -> Unit,
    onConfirmAmount: (Double) -> Unit
) {
    val quickSteps = remember(medication) { DoseSupplyCalculator.generateQuickDoseSteps(medication) }
    var amountText by remember(medication) {
        mutableStateOf(DateTimeFormatters.formatAmount(medication.doseAmount).replace(",", ""))
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text("Log Custom Dose", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = medication.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (quickSteps.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickSteps.forEach { opt ->
                            val raw = DateTimeFormatters.formatAmount(opt.amount).replace(",", "")
                            val label = if (opt.supplySubtitle != null) {
                                "${opt.primaryLabel} (${opt.supplySubtitle})"
                            } else {
                                "$raw ${medication.doseUnit}"
                            }
                            FilterChip(
                                selected = amountText == raw,
                                onClick = { amountText = raw; error = null },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; error = null },
                    label = { Text("Amount taken (${medication.doseUnit})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_dose_amount_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                val parsed = amountText.trim().toDoubleOrNull()
                if (parsed != null && parsed > 0.0) {
                    val deduction = DoseSupplyCalculator.calculateSupplyDeduction(medication, parsed)
                    Text(
                        text = "Deducts ${DoseSupplyCalculator.formatSupplyBadge(deduction, medication.supplyUnitLabel)} from ${DateTimeFormatters.formatAmount(medication.remainingSupply)} remaining",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = amountText.trim().toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        error = "Enter a valid positive dose amount."
                        return@Button
                    }
                    onConfirmAmount(parsed)
                },
                modifier = Modifier.testTag("confirm_custom_dose_button")
            ) {
                Text("Log Taken")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
