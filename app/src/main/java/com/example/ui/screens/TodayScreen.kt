package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.ConditionTagResolver
import com.example.data.model.DoseCheckInTags
import com.example.data.model.IntakeLogEntity
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationEntity
import com.example.data.model.MedicationRole
import com.example.ui.components.AdherenceRing
import com.example.ui.components.BotanicalCard
import com.example.ui.components.CompletedTodayTray
import com.example.ui.components.DosageHighlightBadge
import com.example.ui.components.ExactAlarmPermissionBanner
import com.example.ui.components.NotificationPermissionBanner
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusPill
import com.example.ui.components.medicationFormIcon
import com.example.ui.state.DoseSlotState
import com.example.ui.state.LowSupplyAlertItem
import com.example.ui.state.SageDoseUiState
import com.example.ui.state.TodayDoseItem
import com.example.ui.state.TodayMedicationIntakeSummary
import com.example.util.DateTimeFormatters
import com.example.util.DoseSupplyCalculator
import kotlinx.coroutines.delay

@Composable
fun TodayScreen(
    state: SageDoseUiState,
    needsNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    needsExactAlarmPermission: Boolean,
    onRequestExactAlarmPermission: () -> Unit,
    onTakeDose: (TodayDoseItem, Double?) -> Unit,
    onSkipDose: (TodayDoseItem) -> Unit,
    onUndoDose: (TodayDoseItem) -> Unit,
    onUndoBoosterLog: (IntakeLogEntity) -> Unit,
    onDelayDose: (TodayDoseItem) -> Unit,
    onOpenCustomDose: (TodayDoseItem) -> Unit,
    onOpenExtraBooster: () -> Unit,
    onOpenCheckIn: (IntakeLogEntity, String) -> Unit,
    onLogYesterdayTake: (TodayDoseItem, Double?) -> Unit,
    onLogYesterdaySkip: (TodayDoseItem) -> Unit,
    onOpenRefill: (MedicationEntity) -> Unit,
    onAddMedication: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pendingDoses = remember(state.todayDoses) {
        state.todayDoses.filter { it.state == DoseSlotState.PENDING }
    }
    val completedDoses = remember(state.todayDoses) {
        state.todayDoses.filter { it.state != DoseSlotState.PENDING }
    }
    val nextPendingDose = pendingDoses.firstOrNull()
    val groupedPendingDoses = remember(pendingDoses) { pendingDoses.groupBy { it.bucket } }
    val bucketOrder = listOf("Morning", "Afternoon", "Evening")

    // Default collapsed when upcoming doses remain so upcoming cards stay front-and-center;
    // auto-expanded when all scheduled doses for today are complete.
    var completedExpandedOverride by remember { mutableStateOf<Boolean?>(null) }
    val isCompletedExpanded = completedExpandedOverride ?: pendingDoses.isEmpty()

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Greeting Header
        item(key = "header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${stringResource(R.string.today_title)} • ${DateTimeFormatters.formatFullDateHeader()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = DateTimeFormatters.greetingForCurrentHour(),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Android 13+ Notification Permission Prompt
        if (needsNotificationPermission) {
            item(key = "notif_banner") {
                NotificationPermissionBanner(onRequestPermission = onRequestNotificationPermission)
            }
        }

        // Android 12+ / 14+ Exact Alarm Onboarding Prompt
        if (needsExactAlarmPermission) {
            item(key = "exact_alarm_banner") {
                ExactAlarmPermissionBanner(onRequestPermission = onRequestExactAlarmPermission)
            }
        }

        // Empty State when no medications configured yet
        if (!state.isLoading && state.medications.isEmpty()) {
            item(key = "empty_state") {
                TodayEmptyStateCard(onAddMedication = onAddMedication)
            }
        } else {
            // Daily Progress Hero Card
            item(key = "hero_progress") {
                val progress = if (state.todayScheduledCount > 0) {
                    state.todayTakenCount.toFloat() / state.todayScheduledCount.toFloat()
                } else {
                    0f
                }
                BotanicalCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AdherenceRing(
                                progress = progress,
                                ringSize = 86.dp,
                                strokeWidth = 9.dp
                            )
                            Spacer(modifier = Modifier.width(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${state.todayTakenCount} of ${state.todayScheduledCount} doses taken",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                if (nextPendingDose != null) {
                                    Text(
                                        text = "Next: ${nextPendingDose.medication.name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shuffle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Alert window ${nextPendingDose.windowRangeLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "All scheduled doses for today are complete.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.testTag("today_gentle_momentum_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = state.momentum.headline,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recurring Low-Supply Refill Alert Banner
            if (state.lowSupplyAlerts.isNotEmpty()) {
                item(key = "low_supply_alerts") {
                    LowSupplyAlertCard(
                        alerts = state.lowSupplyAlerts,
                        onRefill = onOpenRefill
                    )
                }
            }

            // Post-Midnight Yesterday Catch-Up Banner
            if (state.yesterdayUnloggedDoses.isNotEmpty()) {
                item(key = "yesterday_catchup") {
                    YesterdayCatchUpCard(
                        yesterdayDateIso = state.yesterdayDateIso,
                        unloggedDoses = state.yesterdayUnloggedDoses,
                        onTake = onLogYesterdayTake,
                        onSkip = onLogYesterdaySkip
                    )
                }
            }

            // Today's Intake ("how much I've had today")
            if (state.todayIntakeSummaries.isNotEmpty()) {
                item(key = "intake_summary_header") {
                    SectionHeaderRow(
                        title = stringResource(R.string.today_intake_summary_title),
                        subtitle = "Cumulative dosage taken so far today"
                    )
                }
                item(key = "intake_summary_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.todayIntakeSummaries, key = { it.medication.id }) { summary ->
                            TodayIntakeSummaryCard(summary = summary, nowMillis = nowMillis)
                        }
                    }
                }
            }

            // Upcoming Scheduled Doses Queue grouped by Morning / Afternoon / Evening + Quick Rescue / Extra PRN CTA
            item(key = "schedule_header") {
                val hasRescueMed = state.medications.any { it.medication.medicationRole == MedicationRole.RESCUE }
                SectionHeaderRow(
                    title = if (pendingDoses.isNotEmpty()) {
                        "Upcoming Doses"
                    } else {
                        stringResource(R.string.today_schedule_title)
                    },
                    subtitle = if (pendingDoses.isNotEmpty()) {
                        "Reminders fire randomly within each safe window"
                    } else {
                        "All scheduled doses for today are done"
                    },
                    trailing = {
                        FilledTonalButton(
                            onClick = onOpenExtraBooster,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("today_extra_booster_button")
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (hasRescueMed) "Rescue / Extra" else "Extra Dose")
                        }
                    }
                )
            }

            bucketOrder.forEach { bucket ->
                val doses = groupedPendingDoses[bucket].orEmpty()
                if (doses.isNotEmpty()) {
                    item(key = "bucket_$bucket") {
                        Text(
                            text = bucket,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(doses, key = { "${it.medication.id}_${it.schedule.id}" }) { item ->
                        TodayDoseCard(
                            item = item,
                            conditionProfiles = state.conditionProfiles,
                            nowMillis = nowMillis,
                            showExactRandomizedTime = state.preferences.showExactRandomizedTime,
                            onTake = { chosenAmount -> onTakeDose(item, chosenAmount) },
                            onSkip = { onSkipDose(item) },
                            onDelay = { onDelayDose(item) },
                            onCustomDose = { onOpenCustomDose(item) }
                        )
                    }
                }
            }

            // Compact, collapsible Completed Today tray (scheduled taken/skipped + unscheduled extra/rescue)
            if (completedDoses.isNotEmpty() || state.todayExtraBoosters.isNotEmpty()) {
                item(key = "completed_today_tray") {
                    CompletedTodayTray(
                        completedScheduled = completedDoses,
                        extraBoosters = state.todayExtraBoosters,
                        expanded = isCompletedExpanded,
                        nowMillis = nowMillis,
                        onToggleExpanded = {
                            completedExpandedOverride = !isCompletedExpanded
                        },
                        onCheckIn = onOpenCheckIn,
                        onUndoScheduled = onUndoDose,
                        onUndoBooster = onUndoBoosterLog
                    )
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}

@Composable
private fun TodayEmptyStateCard(onAddMedication: () -> Unit) {
    BotanicalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_botanical_calm),
                contentDescription = "Calm botanical apothecary illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.today_empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.today_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onAddMedication,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("today_add_first_medication_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.today_add_first_med))
                }
            }
        }
    }
}

@Composable
private fun LowSupplyAlertCard(
    alerts: List<LowSupplyAlertItem>,
    onRefill: (MedicationEntity) -> Unit
) {
    BotanicalCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
        borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Inventory2,
                    contentDescription = "Low supply warning",
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.today_low_supply_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            alerts.forEach { alert ->
                val med = alert.medication
                val forecast = alert.forecast
                val remainStr = "${DateTimeFormatters.formatAmount(med.remainingSupply)} ${med.supplyUnitLabel} left"
                val typicalStr = if (forecast.typicalDaysLeft <= 0) "<1d" else "~${forecast.typicalDaysLeft}d"
                val daysStr = if (forecast.hasDistinctMaxRange && forecast.maxDoseDaysLeft < forecast.typicalDaysLeft) {
                    val maxStr = if (forecast.maxDoseDaysLeft <= 0) "<1d" else "~${forecast.maxDoseDaysLeft}d"
                    "$typicalStr typical • $maxStr at max"
                } else {
                    "$typicalStr • runs out ${forecast.estimatedRunOutDate}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = med.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "$remainStr ($daysStr)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f)
                        )
                    }
                    FilledTonalButton(
                        onClick = { onRefill(med) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier.testTag("today_refill_button_${med.id}")
                    ) {
                        Text(stringResource(R.string.action_refill))
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayIntakeSummaryCard(
    summary: TodayMedicationIntakeSummary,
    nowMillis: Long
) {
    val progress = if (summary.totalAmountScheduled > 0.0) {
        (summary.totalAmountTaken / summary.totalAmountScheduled).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    BotanicalCard(
        modifier = Modifier.width(220.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = medicationFormIcon(summary.medication.form),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = summary.medication.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val targetTotalText = if (summary.totalAmountMaxScheduled != null &&
                summary.totalAmountMaxScheduled > summary.totalAmountScheduled
            ) {
                "${DateTimeFormatters.formatAmount(summary.totalAmountScheduled)}–${
                    DateTimeFormatters.formatDose(summary.totalAmountMaxScheduled, summary.unit)
                }"
            } else {
                DateTimeFormatters.formatDose(summary.totalAmountScheduled, summary.unit)
            }
            Text(
                text = "${DateTimeFormatters.formatAmount(summary.totalAmountTaken)} / $targetTotalText",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            )
            Text(
                text = "${summary.dosesTaken} of ${summary.dosesScheduled} scheduled today",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (summary.lastTakenMillis != null) {
                val elapsed = DateTimeFormatters.formatElapsedSince(summary.lastTakenMillis, nowMillis)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Time since last dose",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Last: $elapsed",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodayDoseCard(
    item: TodayDoseItem,
    conditionProfiles: List<ConditionProfileEntity>,
    nowMillis: Long,
    showExactRandomizedTime: Boolean,
    onTake: (Double?) -> Unit,
    onSkip: () -> Unit,
    onDelay: () -> Unit,
    onCustomDose: () -> Unit
) {
    val med = item.medication
    val quickSteps = remember(med) { DoseSupplyCalculator.generateQuickDoseSteps(med) }
    val conditionNames = remember(med.conditionKeysCsv, conditionProfiles) {
        ConditionTagResolver.resolveConditionNames(med, conditionProfiles)
    }
    val hasMultipleSteps = quickSteps.size > 1
    val isDelayed = item.schedule.delayedUntilMillis > nowMillis

    BotanicalCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_dose_card_${med.id}_${item.schedule.id}"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = if (item.state == DoseSlotState.TAKEN) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.state == DoseSlotState.TAKEN) {
                            Icons.Rounded.Check
                        } else {
                            medicationFormIcon(med.form)
                        },
                        contentDescription = med.form.displayName,
                        tint = if (item.state == DoseSlotState.TAKEN) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = med.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusPill(
                            text = "±${med.jitterMinutes}m",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (med.medicationRole != MedicationRole.STANDARD) {
                            val isRescue = med.medicationRole == MedicationRole.RESCUE
                            StatusPill(
                                text = med.medicationRole.badgeLabel ?: "",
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
                        } else if (med.isAsNeeded) {
                            StatusPill(
                                text = "As Needed",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val formDetail = if (med.strengthPerUnit != null && med.strengthPerUnit > 0.0) {
                        val sLabel = DoseSupplyCalculator.shortSupplyUnit(1.0, med.supplyUnitLabel)
                        "${DateTimeFormatters.formatAmount(med.strengthPerUnit)} ${med.doseUnit}/$sLabel"
                    } else {
                        med.form.displayName
                    }
                    DosageHighlightBadge(
                        dosageText = DateTimeFormatters.formatDoseRange(
                            med.doseAmount,
                            med.maxDoseAmount,
                            med.doseUnit
                        ),
                        formLabel = formDetail,
                        large = false
                    )
                    if (conditionNames.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            conditionNames.forEach { condName ->
                                StatusPill(
                                    text = condName,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${item.scheduledTimeLabel}  •  Window ${item.windowRangeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (item.lastTakenMillis != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Time since last dose",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Last taken ${DateTimeFormatters.formatElapsedSince(item.lastTakenMillis, nowMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (isDelayed) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onDelay() }
                        .testTag("delayed_pill_${med.id}_${item.schedule.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Snooze,
                            contentDescription = "Delayed reminder",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Delayed until ${DateTimeFormatters.formatTimestampTime(item.schedule.delayedUntilMillis)} • Tap to edit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (showExactRandomizedTime && item.schedule.nextRandomizedTriggerMillis > 0L) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Next rolled alert: ${DateTimeFormatters.formatTimestampTime(item.schedule.nextRandomizedTriggerMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (med.instructions.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = med.instructions,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasMultipleSteps) {
                        val rows = quickSteps.chunked(2)
                        rows.forEach { rowSteps ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowSteps.forEach { opt ->
                                    val rawAmt = DateTimeFormatters.formatAmount(opt.amount).replace(",", "")
                                    Button(
                                        onClick = { onTake(opt.amount) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(if (opt.supplySubtitle != null) 54.dp else 48.dp)
                                            .testTag("take_dose_option_${med.id}_${item.schedule.id}_$rawAmt"),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Take ${opt.primaryLabel}",
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    maxLines = 1
                                                )
                                            }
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDelay,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("delay_dose_button_${med.id}_${item.schedule.id}"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delay", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onCustomDose,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("custom_dose_button_${med.id}_${item.schedule.id}"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Custom", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onSkip,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .height(48.dp)
                                    .testTag("skip_dose_button_${med.id}_${item.schedule.id}"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (med.isAsNeeded) "Not Needed" else stringResource(R.string.action_skip),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = { onTake(med.doseAmount) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("take_dose_button_${med.id}_${item.schedule.id}"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_take),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDelay,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("delay_dose_button_${med.id}_${item.schedule.id}"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Delay")
                            }
                            OutlinedButton(
                                onClick = onSkip,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("skip_dose_button_${med.id}_${item.schedule.id}"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (med.isAsNeeded) "Not Needed" else stringResource(R.string.action_skip))
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun YesterdayCatchUpCard(
    yesterdayDateIso: String,
    unloggedDoses: List<TodayDoseItem>,
    onTake: (TodayDoseItem, Double?) -> Unit,
    onSkip: (TodayDoseItem) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val countLabel = if (unloggedDoses.size == 1) "1 unlogged dose" else "${unloggedDoses.size} unlogged doses"

    BotanicalCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("yesterday_catchup_card"),
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("yesterday_catchup_header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = "Catch up on yesterday",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Catch up on Yesterday",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "$countLabel from ${DateTimeFormatters.formatIsoDateShort(yesterdayDateIso)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse yesterday doses" else "Expand yesterday doses",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    unloggedDoses.forEachIndexed { index, item ->
                        val med = item.medication
                        val quickSteps = remember(med) { DoseSupplyCalculator.generateQuickDoseSteps(med) }

                        if (index > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = med.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.scheduledTimeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            DosageHighlightBadge(
                                dosageText = DateTimeFormatters.formatDoseRange(
                                    med.doseAmount,
                                    med.maxDoseAmount,
                                    med.doseUnit
                                ),
                                formLabel = med.form.displayName,
                                large = false
                            )

                            if (quickSteps.size > 1) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    quickSteps.chunked(2).forEach { rowSteps ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowSteps.forEach { opt ->
                                                val amtLabel = DateTimeFormatters.formatAmount(opt.amount).replace(",", "")
                                                Button(
                                                    onClick = { onTake(item, opt.amount) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(if (opt.supplySubtitle != null) 54.dp else 48.dp)
                                                        .testTag("yesterday_take_option_${med.id}_${item.schedule.id}_$amtLabel"),
                                                    shape = RoundedCornerShape(14.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(
                                                                Icons.Rounded.Check,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(16.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(5.dp))
                                                            Text(
                                                                text = "Take ${opt.primaryLabel}",
                                                                style = MaterialTheme.typography.titleMedium.copy(
                                                                    fontSize = 15.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                ),
                                                                maxLines = 1
                                                            )
                                                        }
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
                                    OutlinedButton(
                                        onClick = { onSkip(item) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("yesterday_skip_button_${med.id}_${item.schedule.id}"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (med.isAsNeeded) "Not Needed" else stringResource(R.string.action_skip))
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onTake(item, med.doseAmount) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("yesterday_take_button_${med.id}_${item.schedule.id}"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.action_take),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onSkip(item) },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("yesterday_skip_button_${med.id}_${item.schedule.id}"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (med.isAsNeeded) "Not Needed" else stringResource(R.string.action_skip))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

