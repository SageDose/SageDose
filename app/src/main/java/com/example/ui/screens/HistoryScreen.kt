package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.TextButton
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DoseCheckInTags
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationRole
import com.example.ui.components.BotanicalCard
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusPill
import com.example.ui.state.DailyAdherencePoint
import com.example.ui.state.HeatmapLevel
import com.example.ui.state.HistoryLogRow
import com.example.ui.state.SageDoseUiState
import com.example.ui.theme.LocalSageColors
import com.example.util.DateTimeFormatters

@Composable
fun HistoryScreen(
    state: SageDoseUiState,
    onSelectDate: (String) -> Unit,
    onSelectConditionFilter: (String?) -> Unit,
    onSelectMedFilter: (Long?) -> Unit,
    onOpenExportReport: () -> Unit,
    onOpenLogMissedForDate: (String) -> Unit,
    onOpenCheckIn: (IntakeLogEntity, String) -> Unit,
    onDeleteHistoryLog: (IntakeLogEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val dashboard = state.historyDashboard
    val usedConditionKeys = state.medications
        .flatMap { ConditionTagResolver.parseConditionKeys(it.medication.conditionKeysCsv) }
        .toSet()
    val sortedConditions = state.conditionProfiles.sortedByDescending { it.stableKey in usedConditionKeys }
    val scopedMedications = if (!dashboard.selectedConditionFilterKey.isNullOrBlank()) {
        state.medications.filter {
            ConditionTagResolver.medicationMatchesCondition(it.medication, dashboard.selectedConditionFilterKey)
        }
    } else {
        state.medications
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Doctor Report Export CTA
        item(key = "history_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Daily intake & adherence overview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onOpenExportReport,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_doctor_report_button")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Report")
                }
            }
        }

        // Condition Filter Chips
        if (sortedConditions.isNotEmpty() && state.medications.isNotEmpty()) {
            item(key = "condition_filter_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Filter by Condition",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "cond_filter_all") {
                            FilterChip(
                                selected = dashboard.selectedConditionFilterKey == null,
                                onClick = { onSelectConditionFilter(null) },
                                label = { Text("All Conditions") },
                                modifier = Modifier.testTag("history_condition_filter_all")
                            )
                        }
                        items(sortedConditions, key = { it.stableKey }) { profile ->
                            FilterChip(
                                selected = dashboard.selectedConditionFilterKey == profile.stableKey,
                                onClick = { onSelectConditionFilter(profile.stableKey) },
                                label = { Text(profile.name) },
                                modifier = Modifier.testTag("history_condition_filter_${profile.stableKey}")
                            )
                        }
                    }
                }
            }
        }

        // Medication Filter Chips (scoped to active condition filter)
        if (scopedMedications.isNotEmpty()) {
            item(key = "med_filter_chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "filter_all") {
                        FilterChip(
                            selected = dashboard.selectedMedicationFilterId == null,
                            onClick = { onSelectMedFilter(null) },
                            label = { Text(stringResource(R.string.history_all_meds)) }
                        )
                    }
                    items(scopedMedications, key = { it.medication.id }) { item ->
                        FilterChip(
                            selected = dashboard.selectedMedicationFilterId == item.medication.id,
                            onClick = { onSelectMedFilter(item.medication.id) },
                            label = { Text(item.medication.name) }
                        )
                    }
                }
            }
        }

        // 2x2 Shame-Free Momentum & Rhythm KPI Cards
        item(key = "kpi_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        label = "14-Day Rhythm",
                        value = "${dashboard.activeDaysLast14}/14",
                        supporting = "Days checked in • no reset guilt",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "30-Day Coverage",
                        value = "${dashboard.adherencePercent}%",
                        supporting = "${dashboard.takenCount}/${dashboard.expectedCount} doses",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        label = "Doses Logged",
                        value = "${dashboard.takenCount}",
                        supporting = "Past 30 days",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "Rest / Unlogged",
                        value = "${dashboard.skippedOrMissedCount}",
                        supporting = "Breaks or unlogged slots",
                        accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 30-Day Interactive Calendar Heatmap
        item(key = "heatmap_card") {
            ThirtyDayHeatmapCard(
                points = dashboard.dailyPoints,
                selectedDateIso = dashboard.selectedDateIso,
                onSelectDate = onSelectDate
            )
        }

        // 14-Day Trend Bar Chart
        item(key = "trend_chart_card") {
            FourteenDayBarChartCard(points = dashboard.dailyPoints.takeLast(14))
        }

        // Selected Day Detail Logs + Retroactive "+ Log Dose" Action
        item(key = "selected_day_header") {
            SectionHeaderRow(
                title = DateTimeFormatters.formatIsoDateLong(dashboard.selectedDateIso),
                subtitle = "${dashboard.selectedDayLogs.size} logged event(s)",
                trailing = if (state.medications.isNotEmpty()) {
                    {
                        FilledTonalButton(
                            onClick = { onOpenLogMissedForDate(dashboard.selectedDateIso) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("history_log_missed_dose_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Log Dose")
                        }
                    }
                } else null
            )
        }

        if (dashboard.selectedDayLogs.isEmpty()) {
            item(key = "selected_day_empty") {
                BotanicalCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.history_no_logs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.medications.isNotEmpty()) {
                            Text(
                                text = "Forgot to log before midnight? Tap Log Dose above to add an entry for this date.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(dashboard.selectedDayLogs, key = { it.log.id }) { row ->
                HistoryLogCard(
                    row = row,
                    onCheckIn = { onOpenCheckIn(row.log, row.medicationName) },
                    onDelete = { onDeleteHistoryLog(row.log) }
                )
            }
        }

        item(key = "history_bottom_spacer") {
            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}

@Composable
private fun KpiMetricCard(
    label: String,
    value: String,
    supporting: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    BotanicalCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ThirtyDayHeatmapCard(
    points: List<DailyAdherencePoint>,
    selectedDateIso: String,
    onSelectDate: (String) -> Unit
) {
    val sageColors = LocalSageColors.current
    val rows = points.chunked(6)

    BotanicalCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "30-Day Adherence Map",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap a day to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { weekChunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        weekChunk.forEach { pt ->
                            val isSelected = pt.isoDate == selectedDateIso
                            val tileColor = when (pt.level) {
                                HeatmapLevel.FULL -> sageColors.heatmapFull
                                HeatmapLevel.PARTIAL -> sageColors.heatmapPartial
                                HeatmapLevel.MISSED -> sageColors.heatmapMissed
                                HeatmapLevel.EMPTY -> sageColors.heatmapEmpty
                            }
                            val textColor = when (pt.level) {
                                HeatmapLevel.FULL, HeatmapLevel.MISSED -> Color.White
                                HeatmapLevel.PARTIAL -> if (sageColors.isDark) Color.White else MaterialTheme.colorScheme.onSurface
                                HeatmapLevel.EMPTY -> MaterialTheme.colorScheme.onSurfaceVariant
                            }

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.15f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectDate(pt.isoDate) }
                                    .testTag("heatmap_day_${pt.isoDate}"),
                                shape = RoundedCornerShape(12.dp),
                                color = tileColor,
                                border = if (isSelected) {
                                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.onBackground)
                                } else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = pt.dayOfMonth,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = textColor,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        repeat(6 - weekChunk.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeatmapLegendItem("Full", sageColors.heatmapFull)
                HeatmapLegendItem("Partial", sageColors.heatmapPartial)
                HeatmapLegendItem("Rest", sageColors.heatmapMissed)
                HeatmapLegendItem("None", sageColors.heatmapEmpty)
            }
        }
    }
}

@Composable
private fun HeatmapLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FourteenDayBarChartCard(points: List<DailyAdherencePoint>) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val missedColor = MaterialTheme.colorScheme.tertiary

    BotanicalCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "14-Day Daily Completion Trend",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(14.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                if (points.isEmpty()) return@Canvas
                val gapPx = 6.dp.toPx()
                val totalGap = gapPx * (points.size - 1)
                val barWidth = ((size.width - totalGap) / points.size).coerceAtLeast(4f)
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                points.forEachIndexed { index, pt ->
                    val left = index * (barWidth + gapPx)
                    // Background track
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = corner
                    )
                    if (pt.adherenceRatio > 0f) {
                        val barHeight = (size.height * pt.adherenceRatio).coerceAtLeast(8.dp.toPx())
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = corner
                        )
                    } else if (pt.level == HeatmapLevel.MISSED) {
                        val stubHeight = 10.dp.toPx()
                        drawRoundRect(
                            color = missedColor,
                            topLeft = Offset(left, size.height - stubHeight),
                            size = Size(barWidth, stubHeight),
                            cornerRadius = corner
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = points.firstOrNull()?.let { DateTimeFormatters.formatIsoDateShort(it.isoDate) } ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Today",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryLogCard(
    row: HistoryLogRow,
    onCheckIn: () -> Unit,
    onDelete: () -> Unit
) {
    val log = row.log
    val isTaken = log.status == IntakeStatus.TAKEN
    val tags = DoseCheckInTags.parse(log.feelTagsCsv)
    val triggers = DoseCheckInTags.parse(log.triggerTagsCsv)

    BotanicalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isTaken) Icons.Rounded.CheckCircle else Icons.Rounded.RemoveCircleOutline,
                    contentDescription = log.status.label,
                    tint = if (isTaken) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = row.medicationName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        row.medicationRole.badgeLabel?.let { badge ->
                            StatusPill(
                                text = badge,
                                containerColor = if (row.medicationRole == MedicationRole.RESCUE) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = if (row.medicationRole == MedicationRole.RESCUE) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = DateTimeFormatters.formatDose(log.doseAmountSnapshot, log.doseUnitSnapshot) +
                            if (row.conditionLabels.isNotEmpty()) " • ${row.conditionLabels.joinToString(", ")}" else "",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        val schedStr = if (log.scheduleId == null) {
                            if (row.medicationRole == MedicationRole.RESCUE) "Rescue / PRN" else "Extra / PRN"
                        } else {
                            "Sched ${DateTimeFormatters.formatTime12h(log.scheduledHour, log.scheduledMinute)}"
                        }
                        val actualStr = DateTimeFormatters.formatTimestampTime(log.actualTimestampMillis)
                        Text(
                            text = if (isTaken) "$schedStr • Taken $actualStr" else schedStr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (log.note.isNotBlank()) {
                        Text(
                            text = log.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = log.status.label,
                    containerColor = if (isTaken) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    contentColor = if (isTaken) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    }
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_history_log_${log.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove log entry",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isTaken) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tags.isNotEmpty() || triggers.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            tags.forEach { tag ->
                                StatusPill(
                                    text = tag,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            triggers.forEach { trigger ->
                                StatusPill(
                                    text = "Trigger: $trigger",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = onCheckIn,
                        modifier = Modifier.testTag("history_checkin_log_${log.id}")
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (tags.isEmpty() && triggers.isEmpty()) "+ Check-in" else "Edit Tags")
                    }
                }
            }
        }
    }
}
