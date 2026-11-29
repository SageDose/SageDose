package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DoseCheckInTags
import com.example.data.model.IntakeLogEntity
import com.example.data.model.MedicationRole
import com.example.ui.state.DoseSlotState
import com.example.ui.state.HistoryLogRow
import com.example.ui.state.TodayDoseItem
import com.example.util.DateTimeFormatters

/**
 * Compact, collapsible tray for doses already completed today (taken, skipped, or extra/rescue).
 * Keeps upcoming doses front-and-center while keeping Check-in and Undo 1 tap away.
 */
@Composable
fun CompletedTodayTray(
    completedScheduled: List<TodayDoseItem>,
    extraBoosters: List<HistoryLogRow>,
    expanded: Boolean,
    nowMillis: Long,
    onToggleExpanded: () -> Unit,
    onCheckIn: (IntakeLogEntity, String) -> Unit,
    onUndoScheduled: (TodayDoseItem) -> Unit,
    onUndoBooster: (IntakeLogEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCount = completedScheduled.size + extraBoosters.size
    if (totalCount == 0) return

    val takenScheduledCount = completedScheduled.count { it.state == DoseSlotState.TAKEN }
    val skippedCount = completedScheduled.count { it.state == DoseSlotState.SKIPPED }
    val totalTaken = takenScheduledCount + extraBoosters.size

    // Most recent taken dose without check-in tags yet, surfaced as a 1-tap shortcut when collapsed
    val quickCheckInCandidate: Pair<IntakeLogEntity, String>? = remember(completedScheduled, extraBoosters) {
        val scheduledTaken = completedScheduled.mapNotNull { item ->
            val log = item.log
            if (item.state == DoseSlotState.TAKEN && log != null) log to item.medication.name else null
        }
        val boosterTaken = extraBoosters.map { it.log to it.medicationName }
        (scheduledTaken + boosterTaken)
            .sortedByDescending { it.first.actualTimestampMillis }
            .firstOrNull { (log, _) ->
                DoseCheckInTags.parse(log.feelTagsCsv).isEmpty() &&
                    DoseCheckInTags.parse(log.triggerTagsCsv).isEmpty() &&
                    log.note.isBlank()
            }
    }

    val summaryParts = buildList {
        if (totalTaken > 0) add("$totalTaken taken")
        if (skippedCount > 0) add("$skippedCount skipped")
        if (extraBoosters.isNotEmpty()) add("${extraBoosters.size} extra")
    }.joinToString(" • ")

    BotanicalCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("completed_today_tray"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact collapsible header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("completed_today_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Completed Today ($totalCount)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (expanded) summaryParts else "$summaryParts • Tap for check-in",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!expanded && quickCheckInCandidate != null) {
                    FilledTonalButton(
                        onClick = { onCheckIn(quickCheckInCandidate.first, quickCheckInCandidate.second) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("completed_tray_quick_checkin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = "Quick check-in",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Check-in",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Hide completed doses" else "Show completed doses",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 8.dp, bottom = 8.dp)
                ) {
                    completedScheduled.forEach { item ->
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        CompactCompletedScheduledRow(
                            item = item,
                            nowMillis = nowMillis,
                            onCheckIn = { log -> onCheckIn(log, item.medication.name) },
                            onUndo = { onUndoScheduled(item) }
                        )
                    }

                    extraBoosters.forEach { row ->
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        CompactCompletedBoosterRow(
                            row = row,
                            nowMillis = nowMillis,
                            onCheckIn = { onCheckIn(row.log, row.medicationName) },
                            onUndo = { onUndoBooster(row.log) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactCompletedScheduledRow(
    item: TodayDoseItem,
    nowMillis: Long,
    onCheckIn: (IntakeLogEntity) -> Unit,
    onUndo: () -> Unit
) {
    val med = item.medication
    val isTaken = item.state == DoseSlotState.TAKEN
    val log = item.log
    val savedTags = remember(log?.feelTagsCsv) { log?.let { DoseCheckInTags.parse(it.feelTagsCsv) }.orEmpty() }
    val savedTriggers = remember(log?.triggerTagsCsv) { log?.let { DoseCheckInTags.parse(it.triggerTagsCsv) }.orEmpty() }
    val totalTags = savedTags.size + savedTriggers.size

    val subtitle = if (isTaken && log != null) {
        val doseText = DateTimeFormatters.formatDose(log.doseAmountSnapshot, log.doseUnitSnapshot)
        val elapsed = DateTimeFormatters.formatElapsedSince(log.actualTimestampMillis, nowMillis)
        "$doseText • $elapsed"
    } else {
        val skipWord = if (med.isAsNeeded) "Not needed" else "Skipped"
        "$skipWord • ${item.scheduledTimeLabel}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("today_dose_card_${med.id}_${item.schedule.id}"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(
                        if (isTaken) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isTaken) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = if (isTaken) "Taken" else "Skipped",
                    tint = if (isTaken) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    },
                    modifier = Modifier.size(15.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = med.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isTaken && log != null) {
                FilledTonalButton(
                    onClick = { onCheckIn(log) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("checkin_dose_button_${med.id}_${item.schedule.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (totalTags == 0) "Check-in" else "Tags ($totalTags)",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = onUndo,
                modifier = Modifier.testTag("undo_dose_button_${med.id}_${item.schedule.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Undo,
                    contentDescription = "Undo ${med.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (savedTags.isNotEmpty() || savedTriggers.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(start = 34.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                savedTags.forEach { tag ->
                    StatusPill(
                        text = tag,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                savedTriggers.forEach { trigger ->
                    StatusPill(
                        text = "Trigger: $trigger",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactCompletedBoosterRow(
    row: HistoryLogRow,
    nowMillis: Long,
    onCheckIn: () -> Unit,
    onUndo: () -> Unit
) {
    val log = row.log
    val tags = remember(log.feelTagsCsv) { DoseCheckInTags.parse(log.feelTagsCsv) }
    val triggers = remember(log.triggerTagsCsv) { DoseCheckInTags.parse(log.triggerTagsCsv) }
    val totalTags = tags.size + triggers.size
    val elapsed = DateTimeFormatters.formatElapsedSince(log.actualTimestampMillis, nowMillis)
    val doseText = DateTimeFormatters.formatDose(log.doseAmountSnapshot, log.doseUnitSnapshot)
    val isRescue = row.medicationRole == MedicationRole.RESCUE

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("today_booster_card_${log.id}"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(
                        if (isRescue) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = if (isRescue) "Rescue dose" else "Extra dose",
                    tint = if (isRescue) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.size(15.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = row.medicationName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPill(
                        text = if (isRescue) "Rescue" else "Extra",
                        containerColor = if (isRescue) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = if (isRescue) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    )
                }
                Text(
                    text = "$doseText • $elapsed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalButton(
                onClick = onCheckIn,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("checkin_booster_button_${log.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (totalTags == 0) "Check-in" else "Tags ($totalTags)",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onUndo,
                modifier = Modifier.testTag("undo_booster_button_${log.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Undo,
                    contentDescription = "Undo ${row.medicationName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (tags.isNotEmpty() || triggers.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(start = 34.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tags.forEach { tag ->
                    StatusPill(
                        text = tag,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                triggers.forEach { trigger ->
                    StatusPill(
                        text = "Trigger: $trigger",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
    }
}
