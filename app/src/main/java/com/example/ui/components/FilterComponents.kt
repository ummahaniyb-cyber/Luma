package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.media.FilterEngine
import com.example.model.FilterParams
import com.example.model.FilterPreset
import java.io.File
import kotlin.math.roundToInt

/**
 * Renders an image (either an offline File path or R.drawable.img_filter_sample)
 * with zero-copy ColorMatrix filtering and an optional smooth radial vignette overlay.
 */
@Composable
fun FilteredImageSurface(
    model: Any,
    params: FilterParams,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val colorFilter = remember(params) { FilterEngine.toComposeColorFilter(params) }
    val previewPainter = if (LocalInspectionMode.current && model is Int) {
        painterResource(model)
    } else {
        null
    }

    Box(modifier = modifier) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            placeholder = previewPainter,
            error = previewPainter,
            colorFilter = colorFilter,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
        if (params.vignette > 0.01f) {
            val edgeAlpha = (params.vignette * 0.72f).coerceIn(0f, 0.82f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0.35f to Color.Transparent,
                                0.72f to Color.Black.copy(alpha = edgeAlpha * 0.25f),
                                1.0f to Color.Black.copy(alpha = edgeAlpha),
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Horizontal filter preset swatch strip with live preview thumbnails.
 */
@Composable
fun FilterPresetStrip(
    presets: List<FilterPreset>,
    selectedPresetId: String,
    previewModel: Any,
    onSelect: (FilterPreset) -> Unit,
    modifier: Modifier = Modifier,
    onDarkOverlay: Boolean = false,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(presets, key = { it.id }) { preset ->
            val isSelected = preset.id == selectedPresetId
            val borderColor by animateColorAsState(
                targetValue = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    onDarkOverlay -> Color.White.copy(alpha = 0.22f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "preset_border",
            )
            val labelColor = when {
                isSelected -> MaterialTheme.colorScheme.primary
                onDarkOverlay -> Color.White.copy(alpha = 0.88f)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(preset) }
                    .padding(vertical = 4.dp)
                    .testTag("filter_chip_${preset.id}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(12.dp),
                        ),
                ) {
                    FilteredImageSurface(
                        model = previewModel,
                        params = preset.params,
                        contentDescription = preset.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (!preset.isBuiltIn) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.size(10.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun FilterSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onDarkOverlay: Boolean = false,
    testTag: String? = null,
) {
    val textColor = if (onDarkOverlay) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (onDarkOverlay) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
    val displayPercent = ((value) * 100f).roundToInt()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = textColor,
            )
            Text(
                text = if (displayPercent > 0 && valueRange.start < 0f) "+$displayPercent" else "$displayPercent",
                style = MaterialTheme.typography.labelMedium,
                color = mutedColor,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = if (onDarkOverlay) Color.White.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        )
    }
}

fun photoModelOrSample(path: String?): Any {
    if (path.isNullOrBlank()) return R.drawable.img_filter_sample
    if (path.startsWith("content://") || path.startsWith("file://")) {
        return android.net.Uri.parse(path)
    }
    val f = File(path)
    return if (f.exists()) f else R.drawable.img_filter_sample
}

fun albumCoverModel(path: String?): Any? {
    if (path.isNullOrBlank()) return null
    if (path.startsWith("content://") || path.startsWith("file://")) {
        return android.net.Uri.parse(path)
    }
    val f = File(path)
    return if (f.exists()) f else null
}
