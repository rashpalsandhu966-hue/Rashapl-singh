package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MonoTelemetryStyle
import kotlin.math.roundToInt

private data class PipelineStage(
    val title: String,
    val subtitle: String,
    val detail: String,
    val icon: ImageVector
)

private val PIPELINE_STAGES = listOf(
    PipelineStage(
        title = "1. Voice Command",
        subtitle = "SpeechRecognizer (hi-IN / en-IN / en-US)",
        detail = "Captures spoken intent via RECORD_AUDIO or text input and initializes the agent goal.",
        icon = Icons.Outlined.Mic
    ),
    PipelineStage(
        title = "2. Screen Screenshot",
        subtitle = "MediaProjection + VirtualDisplay",
        detail = "ScreenCaptureService reads live RGBA frames via ImageReader inside a mediaProjection foreground service.",
        icon = Icons.Outlined.ScreenshotMonitor
    ),
    PipelineStage(
        title = "3. Gemini Vision Brain",
        subtitle = "Firebase AI Logic · gemini-4-hydrogen",
        detail = "Inspects the scaled screenshot alongside device pixel dimensions and step history to plan the next UI move.",
        icon = Icons.Outlined.AutoAwesome
    ),
    PipelineStage(
        title = "4. Structured JSON Action",
        subtitle = "responseSchema -> tap / swipe / type / open_app",
        detail = "Strict schema output maps visual elements directly into pixel-accurate coordinates and action payloads.",
        icon = Icons.Outlined.Code
    ),
    PipelineStage(
        title = "5. Accessibility Execution Loop",
        subtitle = "AiAgentService · Observe -> Think -> Act",
        detail = "Dispatches real touch gestures and node text edits until Gemini returns action=\"done\" or max steps.",
        icon = Icons.Outlined.AccessibilityNew
    )
)

@Composable
fun BlueprintScreen(
    maxSteps: Int,
    onMaxStepsChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Agent Loop Blueprint",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "How VisionPilot connects Voice, MediaProjection, Gemini Vision, and Accessibility.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Loop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Max Steps Per Task",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "$maxSteps steps",
                                style = MonoTelemetryStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = maxSteps.toFloat(),
                            onValueChange = { onMaxStepsChange(it.roundToInt()) },
                            valueRange = 1f..15f,
                            steps = 13
                        )
                    }
                }
            }

            itemsIndexed(PIPELINE_STAGES) { _, stage ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ) {
                            Icon(
                                imageVector = stage.icon,
                                contentDescription = stage.title,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stage.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stage.subtitle,
                                style = MonoTelemetryStyle,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = stage.detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
