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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.data.model.ConditionProfileEntity
import com.example.data.model.DoseCheckInTags

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConditionManagerDialog(
    profiles: List<ConditionProfileEntity>,
    onDismiss: () -> Unit,
    onCreateNew: () -> Unit,
    onEditCondition: (ConditionProfileEntity) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.LocalOffer,
                contentDescription = "Conditions and check-in tags",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Conditions & Check-In Tags",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Attach conditions to any medication to dynamically customize its check-in response and trigger tags.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onCreateNew,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("create_custom_condition_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create Custom Condition")
                }

                profiles.forEach { profile ->
                    val responses = DoseCheckInTags.parse(profile.responseTagsCsv)
                    val triggers = DoseCheckInTags.parse(profile.triggerTagsCsv)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("condition_profile_row_${profile.stableKey}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    StatusPill(
                                        text = if (profile.isBuiltIn) "Built-in" else "Custom",
                                        containerColor = if (profile.isBuiltIn) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        },
                                        contentColor = if (profile.isBuiltIn) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                }
                                IconButton(
                                    onClick = { onEditCondition(profile) },
                                    modifier = Modifier.testTag("edit_condition_button_${profile.stableKey}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit ${profile.name} tags",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Text(
                                text = buildString {
                                    append("${responses.size} response tag(s)")
                                    if (triggers.isNotEmpty()) {
                                        append(" • ${triggers.size} trigger tag(s)")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                responses.take(4).forEach { tag ->
                                    StatusPill(
                                        text = tag,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                triggers.take(2).forEach { trigger ->
                                    StatusPill(
                                        text = trigger,
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConditionEditorDialog(
    existing: ConditionProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (
        existingStableKey: String?,
        name: String,
        responseTags: List<String>,
        triggerTags: List<String>
    ) -> Unit,
    onResetBuiltIn: ((String) -> Unit)? = null,
    onDeleteCustom: ((String) -> Unit)? = null
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    val responseTags = remember(existing) {
        mutableStateListOf<String>().apply {
            addAll(existing?.let { DoseCheckInTags.parse(it.responseTagsCsv) }.orEmpty())
        }
    }
    val triggerTags = remember(existing) {
        mutableStateListOf<String>().apply {
            addAll(existing?.let { DoseCheckInTags.parse(it.triggerTagsCsv) }.orEmpty())
        }
    }
    var newResponseInput by remember { mutableStateOf("") }
    var newTriggerInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun addResponseTag() {
        val cleaned = newResponseInput.trim().replace(",", " ")
        if (cleaned.isNotEmpty() && responseTags.none { it.equals(cleaned, ignoreCase = true) }) {
            responseTags.add(cleaned)
            errorText = null
        }
        newResponseInput = ""
    }

    fun addTriggerTag() {
        val cleaned = newTriggerInput.trim().replace(",", " ")
        if (cleaned.isNotEmpty() && triggerTags.none { it.equals(cleaned, ignoreCase = true) }) {
            triggerTags.add(cleaned)
        }
        newTriggerInput = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = when {
                    existing == null -> "New Custom Condition"
                    existing.isBuiltIn -> "Customize ${existing.name}"
                    else -> "Edit Condition"
                },
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    enabled = existing == null || !existing.isBuiltIn,
                    label = { Text("Condition Name") },
                    placeholder = { Text("e.g., Arthritis, GERD, Eczema, Sleep") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("condition_name_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                // Check-in response tags
                Text(
                    text = "Check-In Response Tags",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Quick 1-tap outcomes, relief, or side-effect chips shown after taking a dose.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newResponseInput,
                        onValueChange = { newResponseInput = it },
                        label = { Text("Add response tag") },
                        placeholder = { Text("e.g., Joint Relief, Mild Nausea") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("condition_response_tag_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    FilledTonalIconButton(
                        onClick = { addResponseTag() },
                        enabled = newResponseInput.trim().isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("add_response_tag_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add response tag")
                    }
                }
                if (responseTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        responseTags.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { responseTags.remove(tag) },
                                label = { Text(tag) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove $tag",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Trigger / context tags (optional)
                Text(
                    text = "Trigger / Context Tags (Optional)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Shown as a separate Triggers section during check-in (e.g., Pollen, Exercise, Cold Air, Spicy Food).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newTriggerInput,
                        onValueChange = { newTriggerInput = it },
                        label = { Text("Add trigger tag") },
                        placeholder = { Text("e.g., Pollen, Exercise, Cold Air") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("condition_trigger_tag_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    FilledTonalIconButton(
                        onClick = { addTriggerTag() },
                        enabled = newTriggerInput.trim().isNotEmpty(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("add_trigger_tag_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add trigger tag")
                    }
                }
                if (triggerTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        triggerTags.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { triggerTags.remove(tag) },
                                label = { Text(tag) },
                                colors = InputChipDefaults.inputChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    selectedTrailingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ),
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove trigger $tag",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                if (existing != null && existing.isBuiltIn && onResetBuiltIn != null) {
                    OutlinedButton(
                        onClick = { onResetBuiltIn(existing.stableKey) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("reset_builtin_condition_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset to Default Tags")
                    }
                }

                if (existing != null && !existing.isBuiltIn && onDeleteCustom != null) {
                    OutlinedButton(
                        onClick = { onDeleteCustom(existing.stableKey) },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_custom_condition_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Custom Condition")
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        errorText = "Please enter a condition name."
                        return@Button
                    }
                    // Include any pending text typed into the input fields
                    if (newResponseInput.trim().isNotEmpty()) {
                        addResponseTag()
                    }
                    if (newTriggerInput.trim().isNotEmpty()) {
                        addTriggerTag()
                    }
                    if (responseTags.isEmpty()) {
                        errorText = "Add at least one check-in response tag."
                        return@Button
                    }
                    onSave(
                        existing?.stableKey,
                        trimmedName,
                        responseTags.toList(),
                        triggerTags.toList()
                    )
                },
                modifier = Modifier.testTag("save_condition_profile_button")
            ) {
                Text("Save Condition")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
