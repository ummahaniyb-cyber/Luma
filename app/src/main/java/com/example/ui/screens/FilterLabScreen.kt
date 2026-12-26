package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BuiltInFilters
import com.example.model.FilterParams
import com.example.model.FilterPreset
import com.example.ui.components.FilterPresetStrip
import com.example.ui.components.FilterSliderRow
import com.example.ui.components.FilteredImageSurface
import com.example.ui.components.TextInputDialog
import com.example.ui.components.photoModelOrSample

@Composable
fun FilterLabScreen(
    presets: List<FilterPreset>,
    previewImagePath: String?,
    onSavePreset: (String, FilterParams, String?) -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activePresetId by remember { mutableStateOf(BuiltInFilters.ALL[1].id) }
    var workingParams by remember {
        mutableStateOf(
            presets.firstOrNull { it.id == activePresetId }?.params ?: BuiltInFilters.ALL[1].params
        )
    }
    var showSaveDialog by remember { mutableStateOf(false) }

    val selectedPreset = presets.firstOrNull { it.id == activePresetId }
    val previewModel = remember(previewImagePath) { photoModelOrSample(previewImagePath) }

    val compareInteraction = remember { MutableInteractionSource() }
    val comparing by compareInteraction.collectIsPressedAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.filters_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.filters_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selectedPreset != null && !selectedPreset.isBuiltIn) {
                FilledTonalIconButton(
                    onClick = {
                        onDeletePreset(selectedPreset.id)
                        activePresetId = BuiltInFilters.ORIGINAL.id
                        workingParams = FilterParams()
                    },
                    modifier = Modifier.testTag("filterlab_delete_preset"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.filters_delete),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // Live preview card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .aspectRatio(4f / 4.4f)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            FilteredImageSurface(
                model = previewModel,
                params = if (comparing) FilterParams() else workingParams,
                contentDescription = stringResource(R.string.cd_filter_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            Surface(
                onClick = {},
                interactionSource = compareInteraction,
                color = Color.Black.copy(alpha = 0.56f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .testTag("filterlab_compare_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (comparing) "ORIGINAL" else "HOLD",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        FilterPresetStrip(
            presets = presets,
            selectedPresetId = activePresetId,
            previewModel = previewModel,
            onSelect = { preset ->
                activePresetId = preset.id
                workingParams = preset.params
            },
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Sliders panel
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                FilterSliderRow(
                    label = stringResource(R.string.filters_brightness),
                    value = workingParams.exposure,
                    valueRange = -1f..1f,
                    onValueChange = { workingParams = workingParams.copy(exposure = it) },
                    testTag = "slider_exposure",
                )
                FilterSliderRow(
                    label = stringResource(R.string.filters_contrast),
                    value = workingParams.contrast,
                    valueRange = -1f..1f,
                    onValueChange = { workingParams = workingParams.copy(contrast = it) },
                    testTag = "slider_contrast",
                )
                FilterSliderRow(
                    label = stringResource(R.string.filters_saturation),
                    value = workingParams.saturation,
                    valueRange = -1f..1f,
                    onValueChange = { workingParams = workingParams.copy(saturation = it) },
                    testTag = "slider_saturation",
                )
                FilterSliderRow(
                    label = stringResource(R.string.filters_warmth),
                    value = workingParams.warmth,
                    valueRange = -1f..1f,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    onValueChange = { workingParams = workingParams.copy(warmth = it) },
                    testTag = "slider_warmth",
                )
                FilterSliderRow(
                    label = stringResource(R.string.filters_tint),
                    value = workingParams.tint,
                    valueRange = -1f..1f,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onValueChange = { workingParams = workingParams.copy(tint = it) },
                    testTag = "slider_tint",
                )
                FilterSliderRow(
                    label = stringResource(R.string.filters_fade),
                    value = workingParams.fade,
                    valueRange = 0f..1f,
                    onValueChange = { workingParams = workingParams.copy(fade = it) },
                    testTag = "slider_fade",
                )
                FilterSliderRow(
                    label = stringResource(R.string.filters_vignette),
                    value = workingParams.vignette,
                    valueRange = 0f..1f,
                    onValueChange = { workingParams = workingParams.copy(vignette = it) },
                    testTag = "slider_vignette",
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = { workingParams = FilterParams() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("filterlab_reset_button"),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.filters_reset))
                    }
                    Button(
                        onClick = { showSaveDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("filterlab_save_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.filters_save_preset))
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        TextInputDialog(
            title = stringResource(R.string.filters_save_preset),
            initialValue = if (selectedPreset != null && !selectedPreset.isBuiltIn) selectedPreset.name else "",
            placeholder = stringResource(R.string.filters_preset_name),
            confirmLabel = stringResource(R.string.action_save),
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                val existingId = selectedPreset?.takeIf { !it.isBuiltIn && it.name.equals(name, ignoreCase = true) }?.id
                onSavePreset(name, workingParams, existingId)
                showSaveDialog = false
            },
        )
    }
}
