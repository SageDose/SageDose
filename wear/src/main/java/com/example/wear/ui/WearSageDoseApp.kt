package com.example.wear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.example.wear.R
import com.example.wear.sync.WatchWearClient
import com.example.wear.sync.WearDoseFormatting
import com.example.wear.sync.WearDoseSnapshotDto
import com.example.wear.sync.WearPreviousDoseDto
import com.example.wear.sync.WearUpcomingDoseDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private sealed interface WatchRoute {
    data object Home : WatchRoute
    data class ModifyUpcoming(val upcoming: WearUpcomingDoseDto, val initialAmount: Double) : WatchRoute
    data class CheckIn(val dose: WearPreviousDoseDto) : WatchRoute
}

@Composable
fun WearSageDoseApp(
    snapshot: WearDoseSnapshotDto?,
    wearClient: WatchWearClient
) {
    val coroutineScope = rememberCoroutineScope()
    var route by remember { mutableStateOf<WatchRoute>(WatchRoute.Home) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    // Per-schedule local inline stepper amount mirroring the home widget
    var stagedScheduleId by remember { mutableStateOf<Long?>(null) }
    var stagedAmount by remember { mutableDoubleStateOf(0.0) }

    val nextUpcoming = snapshot?.nextUpcoming
    LaunchedEffect(nextUpcoming?.scheduleId, nextUpcoming?.plannedAmount) {
        if (nextUpcoming != null && stagedScheduleId != nextUpcoming.scheduleId) {
            stagedScheduleId = nextUpcoming.scheduleId
            stagedAmount = nextUpcoming.plannedAmount
        }
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(2_200L)
            statusBanner = null
        }
    }

    fun showStatus(msg: String) {
        statusBanner = msg
    }

    AppScaffold {
        when (val activeRoute = route) {
            WatchRoute.Home -> {
                WatchHomeScreen(
                    snapshot = snapshot,
                    stagedAmount = if (nextUpcoming != null && stagedScheduleId == nextUpcoming.scheduleId) {
                        stagedAmount
                    } else {
                        nextUpcoming?.plannedAmount ?: 0.0
                    },
                    statusBanner = statusBanner,
                    onStepDown = { upcoming ->
                        val current = if (stagedScheduleId == upcoming.scheduleId) stagedAmount else upcoming.plannedAmount
                        stagedScheduleId = upcoming.scheduleId
                        stagedAmount = WearDoseFormatting.roundDose(current - upcoming.stepSize)
                            .coerceAtLeast(upcoming.minAmount)
                    },
                    onStepUp = { upcoming ->
                        val current = if (stagedScheduleId == upcoming.scheduleId) stagedAmount else upcoming.plannedAmount
                        stagedScheduleId = upcoming.scheduleId
                        stagedAmount = WearDoseFormatting.roundDose(current + upcoming.stepSize)
                            .coerceAtMost(upcoming.maxAmount)
                    },
                    onTakeUpcoming = { upcoming, amount ->
                        coroutineScope.launch {
                            val ok = wearClient.takeDose(upcoming, amount)
                            showStatus(
                                if (ok) {
                                    "Taken ${WearDoseFormatting.formatCompactDose(amount, upcoming.doseUnit)}"
                                } else {
                                    "Phone not connected"
                                }
                            )
                        }
                    },
                    onOpenModifyUpcoming = { upcoming, amount ->
                        route = WatchRoute.ModifyUpcoming(upcoming, amount)
                    },
                    onOpenCheckIn = { prev ->
                        route = WatchRoute.CheckIn(prev)
                    },
                    onRequestSync = {
                        coroutineScope.launch {
                            wearClient.loadLatestDataItem()
                            val ok = wearClient.requestSyncFromPhone()
                            showStatus(if (ok) "Synced with phone" else "Phone not connected")
                        }
                    },
                    onOpenOnPhone = { type ->
                        coroutineScope.launch {
                            val ok = wearClient.openOnPhone(type = type)
                            showStatus(if (ok) "Opened on phone" else "Phone not connected")
                        }
                    }
                )
            }

            is WatchRoute.ModifyUpcoming -> {
                BackHandler { route = WatchRoute.Home }
                WatchModifyUpcomingScreen(
                    upcoming = activeRoute.upcoming,
                    initialAmount = activeRoute.initialAmount,
                    onTakeAmount = { chosen ->
                        coroutineScope.launch {
                            val ok = wearClient.takeDose(activeRoute.upcoming, chosen)
                            showStatus(
                                if (ok) {
                                    "Taken ${WearDoseFormatting.formatCompactDose(chosen, activeRoute.upcoming.doseUnit)}"
                                } else {
                                    "Phone not connected"
                                }
                            )
                            route = WatchRoute.Home
                        }
                    },
                    onDelayMinutes = { mins ->
                        coroutineScope.launch {
                            val ok = wearClient.delayDose(activeRoute.upcoming, mins)
                            showStatus(if (ok) "Delayed +${mins}m" else "Phone not connected")
                            route = WatchRoute.Home
                        }
                    },
                    onSkip = {
                        coroutineScope.launch {
                            val ok = wearClient.skipDose(activeRoute.upcoming)
                            showStatus(if (ok) "Dose skipped" else "Phone not connected")
                            route = WatchRoute.Home
                        }
                    }
                )
            }

            is WatchRoute.CheckIn -> {
                BackHandler { route = WatchRoute.Home }
                WatchCheckInScreen(
                    dose = activeRoute.dose,
                    onSave = { responses, triggers, modifiedDose ->
                        coroutineScope.launch {
                            val ok = wearClient.saveCheckIn(
                                logId = activeRoute.dose.logId,
                                responseTags = responses,
                                triggerTags = triggers,
                                note = activeRoute.dose.note,
                                modifiedDoseAmount = modifiedDose
                            )
                            showStatus(
                                when {
                                    !ok -> "Phone not connected"
                                    modifiedDose != null -> "Dose & check-in saved"
                                    else -> "Check-in saved"
                                }
                            )
                            route = WatchRoute.Home
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun WatchHomeScreen(
    snapshot: WearDoseSnapshotDto?,
    stagedAmount: Double,
    statusBanner: String?,
    onStepDown: (WearUpcomingDoseDto) -> Unit,
    onStepUp: (WearUpcomingDoseDto) -> Unit,
    onTakeUpcoming: (WearUpcomingDoseDto, Double) -> Unit,
    onOpenModifyUpcoming: (WearUpcomingDoseDto, Double) -> Unit,
    onOpenCheckIn: (WearPreviousDoseDto) -> Unit,
    onRequestSync: () -> Unit,
    onOpenOnPhone: (String) -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onRequestSync,
                modifier = Modifier
                    .scrollable(
                        listState,
                        orientation = Orientation.Vertical,
                        reverseDirection = true,
                        overscrollEffect = rememberOverscrollEffect()
                    )
                    .testTag("wear_sync_edge_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = stringResource(R.string.wear_action_sync),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (statusBanner != null) {
                item(key = "status_banner") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (snapshot == null) {
                item(key = "waiting_sync") {
                    Card(
                        onClick = onRequestSync,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .testTag("wear_waiting_sync_card"),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = stringResource(R.string.wear_waiting_sync_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.wear_waiting_sync_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                item(key = "open_phone_empty") {
                    FilledTonalButton(
                        onClick = { onOpenOnPhone("home") },
                        label = { Text(stringResource(R.string.wear_action_open_phone)) },
                        icon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .testTag("wear_open_phone_button")
                    )
                }
                return@TransformingLazyColumn
            }

            // Header eyebrow + today's progress pill
            val upcoming = snapshot.nextUpcoming
            item(key = "header_summary") {
                val eyebrow = when {
                    !snapshot.hasMedications -> stringResource(R.string.app_name).uppercase()
                    upcoming == null -> stringResource(R.string.wear_header_all_done)
                    upcoming.isDelayed -> stringResource(R.string.wear_header_delayed)
                    upcoming.isDueNow -> stringResource(R.string.wear_header_due_now)
                    else -> stringResource(R.string.wear_header_next_dose)
                }
                val eyebrowColor = if (upcoming != null && (upcoming.isDueNow || upcoming.isDelayed)) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.primary
                }
                val progressText = if (snapshot.todayScheduledCount > 0) {
                    "$eyebrow · ${snapshot.todayTakenCount}/${snapshot.todayScheduledCount}"
                } else {
                    eyebrow
                }
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.labelSmall,
                        color = eyebrowColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Zone 1: Next Upcoming Dose Card (mirrors widget's inline stepper + Take + Modify)
            if (upcoming != null) {
                val isModified = abs(stagedAmount - upcoming.defaultAmount) > 0.001
                val compactDose = WearDoseFormatting.formatCompactDose(stagedAmount, upcoming.doseUnit)

                item(key = "next_dose_card_${upcoming.scheduleId}") {
                    Card(
                        onClick = { onOpenModifyUpcoming(upcoming, stagedAmount) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .testTag("wear_next_dose_card"),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = upcoming.medicationName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = upcoming.timeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (upcoming.isDueNow || upcoming.isDelayed) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Inline - / dose / + Stepper Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                FilledTonalIconButton(
                                    onClick = { onStepDown(upcoming) },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("wear_dose_minus")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = stringResource(R.string.wear_cd_decrease_dose),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = compactDose,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isModified) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalIconButton(
                                    onClick = { onStepUp(upcoming) },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("wear_dose_plus")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.wear_cd_increase_dose),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 1-Tap Take + Full Modify Row
                item(key = "next_dose_actions_${upcoming.scheduleId}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onTakeUpcoming(upcoming, stagedAmount) },
                            label = {
                                Text(
                                    text = "${stringResource(R.string.wear_action_take)} $compactDose",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("wear_take_button")
                        )
                        FilledTonalIconButton(
                            onClick = { onOpenModifyUpcoming(upcoming, stagedAmount) },
                            modifier = Modifier
                                .size(IconButtonDefaults.DefaultButtonSize)
                                .testTag("wear_modify_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.wear_cd_modify_dose),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else if (!snapshot.hasMedications) {
                item(key = "no_meds_card") {
                    Card(
                        onClick = { onOpenOnPhone("home") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = stringResource(R.string.wear_empty_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.wear_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item(key = "all_done_card") {
                    Card(
                        onClick = { onOpenOnPhone("extra") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .testTag("wear_all_done_card"),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = stringResource(R.string.wear_all_done_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!snapshot.tomorrowFirstDoseLabel.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = snapshot.tomorrowFirstDoseLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Zone 2: Today's Previous Doses & Easy Check-In
            if (snapshot.hasMedications) {
                item(key = "earlier_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = stringResource(R.string.wear_earlier_today),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (snapshot.previousDosesToday.isEmpty()) {
                    item(key = "no_previous_today") {
                        Text(
                            text = stringResource(R.string.wear_no_logs_yet),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        )
                    }
                } else {
                    items(
                        items = snapshot.previousDosesToday,
                        key = { it.logId }
                    ) { prev ->
                        val doseLabel = WearDoseFormatting.formatCompactDose(prev.doseAmount, prev.doseUnit)
                        val tagCount = prev.feelTags.size + prev.triggerTags.size
                        val secondaryText = when {
                            !prev.isTaken -> "Skipped · ${prev.timeLabel}"
                            prev.hasCheckIn && tagCount > 0 -> "$doseLabel · ${prev.timeLabel} · $tagCount ${if (tagCount == 1) "tag" else "tags"}"
                            prev.hasCheckIn -> "$doseLabel · ${prev.timeLabel} · ${stringResource(R.string.wear_action_checked)}"
                            else -> "$doseLabel · ${prev.timeLabel} · ${stringResource(R.string.wear_action_checkin)}"
                        }

                        if (prev.isTaken && !prev.hasCheckIn) {
                            // Highlight unchecked taken doses with warm tonal emphasis for 1-tap Check-in
                            FilledTonalButton(
                                onClick = { onOpenCheckIn(prev) },
                                label = {
                                    Text(
                                        text = prev.medicationName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                secondaryLabel = {
                                    Text(
                                        text = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.EditNote,
                                        contentDescription = stringResource(R.string.wear_action_checkin),
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    secondaryContentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ),
                                transformation = SurfaceTransformation(transformationSpec),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec)
                                    .testTag("wear_prev_dose_${prev.logId}")
                            )
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    if (prev.isTaken) {
                                        onOpenCheckIn(prev)
                                    } else {
                                        onOpenOnPhone("home")
                                    }
                                },
                                label = {
                                    Text(
                                        text = prev.medicationName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                secondaryLabel = {
                                    Text(
                                        text = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (prev.isTaken) Icons.Rounded.Check else Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = if (prev.isTaken) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.tertiary
                                        }
                                    )
                                },
                                transformation = SurfaceTransformation(transformationSpec),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec)
                                    .testTag("wear_prev_dose_${prev.logId}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchModifyUpcomingScreen(
    upcoming: WearUpcomingDoseDto,
    initialAmount: Double,
    onTakeAmount: (Double) -> Unit,
    onDelayMinutes: (Int) -> Unit,
    onSkip: () -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    var customAmount by remember(upcoming.scheduleId) { mutableDoubleStateOf(initialAmount) }
    val compactCustom = WearDoseFormatting.formatCompactDose(customAmount, upcoming.doseUnit)

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = { onTakeAmount(customAmount) },
                modifier = Modifier
                    .scrollable(
                        listState,
                        orientation = Orientation.Vertical,
                        reverseDirection = true,
                        overscrollEffect = rememberOverscrollEffect()
                    )
                    .testTag("wear_modify_take_edge")
            ) {
                Text("${stringResource(R.string.wear_action_take)} $compactCustom")
            }
        }
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "mod_header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text(
                        text = upcoming.medicationName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Fine stepper card
            item(key = "mod_stepper") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledIconButton(
                        onClick = {
                            customAmount = WearDoseFormatting.roundDose(customAmount - upcoming.stepSize)
                                .coerceAtLeast(upcoming.minAmount)
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("wear_mod_minus")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(R.string.wear_cd_decrease_dose),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = compactCustom,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        onClick = {
                            customAmount = WearDoseFormatting.roundDose(customAmount + upcoming.stepSize)
                                .coerceAtMost(upcoming.maxAmount)
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("wear_mod_plus")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.wear_cd_increase_dose),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (upcoming.quickSteps.size > 1) {
                item(key = "presets_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = stringResource(R.string.wear_modify_presets),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(
                    items = upcoming.quickSteps,
                    key = { "step_$it" }
                ) { stepAmt ->
                    val label = WearDoseFormatting.formatCompactDose(stepAmt, upcoming.doseUnit)
                    FilledTonalButton(
                        onClick = { onTakeAmount(stepAmt) },
                        label = { Text("${stringResource(R.string.wear_action_take)} $label") },
                        icon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .testTag("wear_preset_$stepAmt")
                    )
                }
            }

            // Delay options
            item(key = "delay_header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text(
                        text = stringResource(R.string.wear_modify_delay),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "delay_buttons") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(15 to "+15m", 30 to "+30m", 60 to "+1h").forEach { (mins, text) ->
                        FilledTonalButton(
                            onClick = { onDelayMinutes(mins) },
                            label = {
                                Text(
                                    text = text,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("wear_delay_$mins")
                        )
                    }
                }
            }

            item(key = "skip_button") {
                OutlinedButton(
                    onClick = onSkip,
                    label = {
                        Text(
                            text = if (upcoming.isAsNeeded) {
                                stringResource(R.string.wear_action_not_needed)
                            } else {
                                stringResource(R.string.wear_action_skip)
                            }
                        )
                    },
                    icon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .testTag("wear_skip_button")
                )
            }
        }
    }
}

@Composable
private fun WatchCheckInScreen(
    dose: WearPreviousDoseDto,
    onSave: (responseTags: List<String>, triggerTags: List<String>, modifiedDoseAmount: Double?) -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    var adjustedAmount by remember(dose.logId) { mutableDoubleStateOf(dose.doseAmount) }
    var selectedResponses by remember(dose.logId) { mutableStateOf(dose.feelTags.toSet()) }
    var selectedTriggers by remember(dose.logId) { mutableStateOf(dose.triggerTags.toSet()) }

    val doseChanged = abs(adjustedAmount - dose.doseAmount) > 0.001
    val compactDose = WearDoseFormatting.formatCompactDose(adjustedAmount, dose.doseUnit)

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = {
                    onSave(
                        selectedResponses.toList(),
                        selectedTriggers.toList(),
                        if (doseChanged) adjustedAmount else null
                    )
                },
                modifier = Modifier
                    .scrollable(
                        listState,
                        orientation = Orientation.Vertical,
                        reverseDirection = true,
                        overscrollEffect = rememberOverscrollEffect()
                    )
                    .testTag("wear_checkin_save_edge")
            ) {
                Text(stringResource(R.string.wear_action_save))
            }
        }
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "checkin_header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text(
                        text = "${dose.medicationName} · ${dose.timeLabel}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Inline Logged-Dose Modification Stepper
            item(key = "checkin_dose_stepper") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.wear_checkin_dose_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                adjustedAmount = WearDoseFormatting.roundDose(adjustedAmount - dose.stepSize)
                                    .coerceAtLeast(dose.minAmount)
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("wear_checkin_dose_minus")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = stringResource(R.string.wear_cd_decrease_dose),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = compactDose,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (doseChanged) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = {
                                adjustedAmount = WearDoseFormatting.roundDose(adjustedAmount + dose.stepSize)
                                    .coerceAtMost(dose.maxAmount)
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("wear_checkin_dose_plus")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.wear_cd_increase_dose),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Condition-tailored Effects / Side Effects
            if (dose.availableResponseTags.isNotEmpty()) {
                item(key = "effects_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = stringResource(R.string.wear_checkin_effects),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                items(
                    items = dose.availableResponseTags,
                    key = { "resp_$it" }
                ) { tag ->
                    val checked = tag in selectedResponses
                    CheckboxButton(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            selectedResponses = if (isChecked) {
                                selectedResponses + tag
                            } else {
                                selectedResponses - tag
                            }
                        },
                        label = {
                            Text(
                                text = tag,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .testTag("wear_tag_${tag.lowercase().replace(" ", "_")}")
                    )
                }
            }

            // Condition-tailored Possible Triggers
            if (dose.availableTriggerTags.isNotEmpty()) {
                item(key = "triggers_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = stringResource(R.string.wear_checkin_triggers),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                items(
                    items = dose.availableTriggerTags,
                    key = { "trig_$it" }
                ) { trigger ->
                    val checked = trigger in selectedTriggers
                    CheckboxButton(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            selectedTriggers = if (isChecked) {
                                selectedTriggers + trigger
                            } else {
                                selectedTriggers - trigger
                            }
                        },
                        label = {
                            Text(
                                text = trigger,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .testTag("wear_trigger_${trigger.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }
    }
}
