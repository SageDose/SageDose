package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DosageAdjustmentEntity
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationRole
import com.example.data.model.MedicationWithSchedules
import com.example.ui.components.BotanicalCard
import com.example.ui.components.DosageHighlightBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.medicationFormIcon
import com.example.ui.state.SageDoseUiState
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import com.example.util.RefillForecast

@Composable
fun MedsScreen(
    state: SageDoseUiState,
    onAddMedication: () -> Unit,
    onEditMedication: (MedicationWithSchedules) -> Unit,
    onAdjustDosage: (MedicationEntity) -> Unit,
    onLogRefill: (MedicationEntity) -> Unit,
    onReconcileSupply: (MedicationEntity) -> Unit,
    onDeleteMedication: (MedicationEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "meds_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.meds_title),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${state.medications.size} active prescription(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddMedication,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("meds_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add")
                }
            }
        }

        if (state.medications.isEmpty()) {
            item(key = "meds_empty") {
                BotanicalCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.meds_empty_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.meds_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onAddMedication,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("meds_empty_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.meds_add))
                        }
                    }
                }
            }
        } else {
            items(state.medications, key = { it.medication.id }) { item ->
                MedicationCabinetCard(
                    item = item,
                    conditionProfiles = state.conditionProfiles,
                    forecast = state.refillForecastsByMed[item.medication.id],
                    adjustments = state.dosageAdjustmentsByMed[item.medication.id].orEmpty(),
                    onEdit = { onEditMedication(item) },
                    onAdjustDosage = { onAdjustDosage(item.medication) },
                    onLogRefill = { onLogRefill(item.medication) },
                    onReconcileSupply = { onReconcileSupply(item.medication) },
                    onDelete = { onDeleteMedication(item.medication) }
                )
            }
        }

        item(key = "meds_bottom_spacer") {
            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicationCabinetCard(
    item: MedicationWithSchedules,
    conditionProfiles: List<ConditionProfileEntity>,
    forecast: RefillForecast?,
    adjustments: List<DosageAdjustmentEntity>,
    onEdit: () -> Unit,
    onAdjustDosage: () -> Unit,
    onLogRefill: () -> Unit,
    onReconcileSupply: () -> Unit,
    onDelete: () -> Unit
) {
    val med = item.medication
    val sortedSchedules = item.schedules.sortedWith(compareBy({ it.hour }, { it.minute }))
    val dailyCount = sortedSchedules.count { it.isEnabled }.coerceAtLeast(1)
    val resolvedForecast = forecast ?: DoseSupplyCalculator.computeRefillForecast(med, dailyCount, emptyList())
    val isLowSupply = med.remainingSupply <= med.lowSupplyThreshold
    val isPuffBased = ConditionTagResolver.isPuffBasedSupply(med)
    val conditionNames = remember(med.conditionKeysCsv, conditionProfiles) {
        ConditionTagResolver.resolveConditionNames(med, conditionProfiles)
    }
    val supplyBarScale = (med.lowSupplyThreshold * 4.0).coerceAtLeast(30.0).coerceAtLeast(med.remainingSupply)
    val supplyFraction = (med.remainingSupply / supplyBarScale).toFloat().coerceIn(0f, 1f)
    var showAdjustHistory by remember { mutableStateOf(false) }

    BotanicalCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("medication_card_${med.id}"),
        borderColor = if (isLowSupply) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = medicationFormIcon(med.form),
                        contentDescription = med.form.displayName,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = med.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    DosageHighlightBadge(
                        dosageText = DateTimeFormatters.formatDoseRange(
                            med.doseAmount,
                            med.maxDoseAmount,
                            med.doseUnit,
                            med.isAsNeeded
                        ),
                        formLabel = med.form.displayName,
                        large = true
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_med_button_${med.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "${stringResource(R.string.action_edit)} ${med.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_med_button_${med.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "${stringResource(R.string.action_delete)} ${med.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Role & Condition Tag badges
            if (med.medicationRole != MedicationRole.STANDARD || conditionNames.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    med.medicationRole.badgeLabel?.let { roleBadge ->
                        val isRescue = med.medicationRole == MedicationRole.RESCUE
                        StatusPill(
                            text = roleBadge,
                            containerColor = if (isRescue) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (isRescue) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                    conditionNames.forEach { condName ->
                        StatusPill(
                            text = condName,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Schedule & Anti-Conditioning Window badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sortedSchedules.forEach { slot ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = DateTimeFormatters.formatTime12h(slot.hour, slot.minute),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "±${med.jitterMinutes}m random",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                if (med.strengthPerUnit != null && med.strengthPerUnit > 0.0) {
                    val unitShort = DoseSupplyCalculator.shortSupplyUnit(1.0, med.supplyUnitLabel)
                    val strengthLabel = "${DateTimeFormatters.formatAmount(med.strengthPerUnit)} ${med.doseUnit}/$unitShort" +
                        if (med.allowHalfSteps) " • ½-steps" else ""
                    StatusPill(
                        text = strengthLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else if (med.allowHalfSteps) {
                    StatusPill(
                        text = "½-steps enabled",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            if (med.instructions.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = med.instructions,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            // Supply & Continuous Dual Refill Forecast (Typical + Max-Dose)
            val typicalLabel = if (resolvedForecast.typicalDaysLeft <= 0) "<1d" else "~${resolvedForecast.typicalDaysLeft}d"
            val daysSummary = if (resolvedForecast.hasDistinctMaxRange && resolvedForecast.maxDoseDaysLeft < resolvedForecast.typicalDaysLeft) {
                val maxLabel = if (resolvedForecast.maxDoseDaysLeft <= 0) "<1d" else "~${resolvedForecast.maxDoseDaysLeft}d"
                "$typicalLabel typical • $maxLabel at max"
            } else {
                "$typicalLabel left"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = if (isLowSupply) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${DateTimeFormatters.formatAmount(med.remainingSupply)} ${med.supplyUnitLabel} • $daysSummary",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isLowSupply) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                    )
                }
                if (isLowSupply) {
                    Spacer(modifier = Modifier.width(6.dp))
                    StatusPill(
                        text = "Low Supply",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { supplyFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = if (isLowSupply) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))

            val burnSource = if (resolvedForecast.usingActualHistory) "14d avg" else "scheduled"
            val unitShort = DoseSupplyCalculator.shortSupplyUnit(resolvedForecast.typicalDailyBurn, med.supplyUnitLabel)
            val burnLine = buildString {
                append("${DateTimeFormatters.formatAmount(resolvedForecast.typicalDailyBurn)} $unitShort/day ($burnSource)")
                append(" • Runs out ${resolvedForecast.estimatedRunOutDate}")
                if (resolvedForecast.hasDistinctMaxRange && resolvedForecast.maxDoseDaysLeft < resolvedForecast.typicalDaysLeft) {
                    append(" (earliest ${resolvedForecast.earliestRunOutDate})")
                }
            }
            Text(
                text = burnLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (resolvedForecast.callPharmacyByDate != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Pharmacy lead cue: ${resolvedForecast.callPharmacyByDate} • Alert ≤ ${DateTimeFormatters.formatAmount(med.lowSupplyThreshold)} ${med.supplyUnitLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
                val cadenceLabel = when (med.refillCadenceDays) {
                    1 -> "daily"
                    2 -> "every 2 days"
                    else -> "every ${med.refillCadenceDays} days"
                }
                Text(
                    text = "Refill alert repeats $cadenceLabel when ≤ ${DateTimeFormatters.formatAmount(med.lowSupplyThreshold)} ${med.supplyUnitLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onAdjustDosage,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("adjust_dosage_button_${med.id}"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dose", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onReconcileSupply,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("count_check_button_${med.id}"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Text(if (isPuffBased) "Puff Check" else "Count Check", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onLogRefill,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("log_refill_button_${med.id}"),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refill", maxLines = 1)
                }
            }

            if (adjustments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showAdjustHistory = !showAdjustHistory }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Dosage Adjustments (${adjustments.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = if (showAdjustHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showAdjustHistory) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = showAdjustHistory) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        adjustments.take(5).forEach { adj ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${
                                            DateTimeFormatters.formatDoseRange(
                                                adj.previousDoseAmount,
                                                adj.previousMaxDoseAmount,
                                                adj.previousDoseUnit
                                            )
                                        } → ${
                                            DateTimeFormatters.formatDoseRange(
                                                adj.newDoseAmount,
                                                adj.newMaxDoseAmount,
                                                adj.newDoseUnit
                                            )
                                        }",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = DateTimeFormatters.formatTimestampDate(adj.adjustedAtMillis) +
                                            if (adj.reason.isNotBlank()) " • ${adj.reason}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
