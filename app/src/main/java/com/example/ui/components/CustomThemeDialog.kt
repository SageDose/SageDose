package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CustomPaletteGenerator

private enum class CustomColorRole(val label: String, val helper: String) {
    PRIMARY("Primary", "Buttons, active tabs & progress"),
    SECONDARY("Secondary", "Filter pills & soft containers"),
    TERTIARY("Tertiary", "Rescue tags, alerts & accents")
}

private val QuickPigmentSwatches = listOf(
    0xFF2B6E68.toInt(), // Deep Teal
    0xFF3A7D5C.toInt(), // Emerald Moss
    0xFF2F5E8E.toInt(), // Sapphire Blue
    0xFF5D4C86.toInt(), // Royal Plum
    0xFF9E4468.toInt(), // Berry Rose
    0xFFB8523B.toInt(), // Terracotta Rust
    0xFFC27A2E.toInt(), // Warm Amber
    0xFF758246.toInt(), // Olive Leaf
    0xFF1F7A8C.toInt(), // Aegean Cyan
    0xFF7B4F6B.toInt(), // Mauve Berry
    0xFF475569.toInt(), // Slate Ink
    0xFFD96B52.toInt()  // Coral Clay
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomThemeDialog(
    initialPrimaryArgb: Int,
    initialSecondaryArgb: Int,
    initialTertiaryArgb: Int,
    isDark: Boolean,
    amoledDark: Boolean,
    onDismiss: () -> Unit,
    onApply: (primaryArgb: Int, secondaryArgb: Int, tertiaryArgb: Int) -> Unit
) {
    var primaryArgb by remember { mutableIntStateOf(initialPrimaryArgb) }
    var secondaryArgb by remember { mutableIntStateOf(initialSecondaryArgb) }
    var tertiaryArgb by remember { mutableIntStateOf(initialTertiaryArgb) }
    var selectedRole by remember { mutableStateOf(CustomColorRole.PRIMARY) }

    val activeArgb = when (selectedRole) {
        CustomColorRole.PRIMARY -> primaryArgb
        CustomColorRole.SECONDARY -> secondaryArgb
        CustomColorRole.TERTIARY -> tertiaryArgb
    }

    fun updateActiveArgb(newArgb: Int) {
        val opaque = newArgb or 0xFF000000.toInt()
        when (selectedRole) {
            CustomColorRole.PRIMARY -> primaryArgb = opaque
            CustomColorRole.SECONDARY -> secondaryArgb = opaque
            CustomColorRole.TERTIARY -> tertiaryArgb = opaque
        }
    }

    val hsv = remember(activeArgb) { CustomPaletteGenerator.rgbToHsv(activeArgb) }
    var hexInput by remember(selectedRole) {
        mutableStateOf(CustomPaletteGenerator.formatHexRgb(activeArgb))
    }

    LaunchedEffect(activeArgb) {
        val formatted = CustomPaletteGenerator.formatHexRgb(activeArgb)
        if (CustomPaletteGenerator.parseHexRgb(hexInput) != activeArgb) {
            hexInput = formatted
        }
    }

    val previewColorScheme = remember(primaryArgb, secondaryArgb, tertiaryArgb, isDark, amoledDark) {
        val base = CustomPaletteGenerator.buildCustomColorScheme(
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb,
            tertiaryArgb = tertiaryArgb,
            darkTheme = isDark
        )
        if (isDark && amoledDark) {
            base.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0A),
                surfaceContainer = Color(0xFF121212),
                surfaceContainerHigh = Color(0xFF1B1B1B),
                surfaceVariant = Color(0xFF161616)
            )
        } else {
            base
        }
    }

    val rainbowBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(
                Color(0xFFFF3B30),
                Color(0xFFFFCC00),
                Color(0xFF34C759),
                Color(0xFF00C7BE),
                Color(0xFF007AFF),
                Color(0xFFAF52DE),
                Color(0xFFFF2D55),
                Color(0xFFFF3B30)
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = null,
                tint = previewColorScheme.primary
            )
        },
        title = {
            Text(
                text = "Custom Palette",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live mini preview rendered with the generated accessible scheme
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = previewColorScheme.background,
                    border = BorderStroke(1.dp, previewColorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_theme_live_preview")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Today's Doses",
                                style = MaterialTheme.typography.titleMedium,
                                color = previewColorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            StatusPill(
                                text = "Controller",
                                containerColor = previewColorScheme.secondaryContainer,
                                contentColor = previewColorScheme.onSecondaryContainer
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = previewColorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(
                                    text = "Take",
                                    containerColor = previewColorScheme.primary,
                                    contentColor = previewColorScheme.onPrimary
                                )
                                StatusPill(
                                    text = "Rescue",
                                    containerColor = previewColorScheme.tertiaryContainer,
                                    contentColor = previewColorScheme.onTertiaryContainer
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    listOf(
                                        previewColorScheme.surfaceVariant,
                                        lerp(previewColorScheme.primaryContainer, previewColorScheme.primary, 0.48f),
                                        previewColorScheme.primary,
                                        previewColorScheme.tertiary
                                    ).forEach { cell ->
                                        Box(
                                            modifier = Modifier
                                                .size(11.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(cell)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Role selector (Primary / Secondary / Tertiary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomColorRole.entries.forEach { role ->
                        val roleArgb = when (role) {
                            CustomColorRole.PRIMARY -> primaryArgb
                            CustomColorRole.SECONDARY -> secondaryArgb
                            CustomColorRole.TERTIARY -> tertiaryArgb
                        }
                        val isSelected = selectedRole == role
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Tab) { selectedRole = role }
                                .testTag("custom_role_${role.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(roleArgb))
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                            shape = CircleShape
                                        )
                                )
                                Text(
                                    text = role.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "${selectedRole.label}: ${selectedRole.helper}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Hue Slider with Rainbow Track
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Hue", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${hsv.hue.toInt()}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(rainbowBrush)
                    )
                    Slider(
                        value = hsv.hue,
                        onValueChange = { newHue ->
                            updateActiveArgb(
                                CustomPaletteGenerator.hsvToArgb(
                                    hue = newHue,
                                    saturation = hsv.saturation.coerceAtLeast(0.15f),
                                    value = hsv.value.coerceAtLeast(0.25f)
                                )
                            )
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(activeArgb),
                            activeTrackColor = Color(activeArgb)
                        ),
                        modifier = Modifier.testTag("custom_hue_slider")
                    )
                }

                // Saturation Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Saturation", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${(hsv.saturation * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val satStart = Color(CustomPaletteGenerator.hsvToArgb(hsv.hue, 0f, hsv.value))
                    val satEnd = Color(CustomPaletteGenerator.hsvToArgb(hsv.hue, 1f, hsv.value))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(satStart, satEnd)))
                    )
                    Slider(
                        value = hsv.saturation,
                        onValueChange = { newSat ->
                            updateActiveArgb(CustomPaletteGenerator.hsvToArgb(hsv.hue, newSat, hsv.value))
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(activeArgb),
                            activeTrackColor = Color(activeArgb)
                        ),
                        modifier = Modifier.testTag("custom_saturation_slider")
                    )
                }

                // Brightness Slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Brightness", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${(hsv.value * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val valStart = Color(CustomPaletteGenerator.hsvToArgb(hsv.hue, hsv.saturation, 0.15f))
                    val valEnd = Color(CustomPaletteGenerator.hsvToArgb(hsv.hue, hsv.saturation, 1f))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(valStart, valEnd)))
                    )
                    Slider(
                        value = hsv.value,
                        onValueChange = { newVal ->
                            updateActiveArgb(CustomPaletteGenerator.hsvToArgb(hsv.hue, hsv.saturation, newVal))
                        },
                        valueRange = 0.15f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(activeArgb),
                            activeTrackColor = Color(activeArgb)
                        ),
                        modifier = Modifier.testTag("custom_brightness_slider")
                    )
                }

                // Quick Swatches
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick Swatches",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickPigmentSwatches.forEachIndexed { idx, swatchArgb ->
                            val isMatch = (swatchArgb and 0x00FFFFFF) == (activeArgb and 0x00FFFFFF)
                            val swatchColor = Color(swatchArgb)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isMatch) 2.5.dp else 1.dp,
                                        color = if (isMatch) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = CircleShape
                                    )
                                    .clickable { updateActiveArgb(swatchArgb) }
                                    .testTag("custom_quick_swatch_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isMatch) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected swatch",
                                        tint = if (swatchColor.luminance() > 0.45f) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Hex input + Auto-harmonize button
                val parsedHex = CustomPaletteGenerator.parseHexRgb(hexInput)
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { typed ->
                        val filtered = typed.uppercase().take(7)
                        hexInput = filtered
                        CustomPaletteGenerator.parseHexRgb(filtered)?.let { validArgb ->
                            updateActiveArgb(validArgb)
                        }
                    },
                    label = { Text("${selectedRole.label} Hex") },
                    placeholder = { Text("#2B6E68") },
                    singleLine = true,
                    isError = hexInput.isNotBlank() && parsedHex == null,
                    supportingText = if (hexInput.isNotBlank() && parsedHex == null) {
                        { Text("Enter a 6-digit hex code like #2B6E68") }
                    } else {
                        null
                    },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(activeArgb))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_hex_input")
                )

                FilledTonalButton(
                    onClick = {
                        val (sec, tert) = CustomPaletteGenerator.harmonizeAccentsFromPrimary(primaryArgb)
                        secondaryArgb = sec
                        tertiaryArgb = tert
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("custom_auto_harmonize_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Auto-Match Secondary & Tertiary")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(primaryArgb, secondaryArgb, tertiaryArgb) },
                modifier = Modifier.testTag("custom_theme_apply_button")
            ) {
                Text("Apply Theme")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("custom_theme_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
