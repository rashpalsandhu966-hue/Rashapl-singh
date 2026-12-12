package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.agent.ActionType
import com.example.agent.AgentAction

@Composable
fun ScreenPreviewWithTargets(
    bitmap: Bitmap?,
    actions: List<AgentAction>,
    screenWidth: Int,
    screenHeight: Int,
    modifier: Modifier = Modifier
) {
    val ratio = if (screenWidth > 0 && screenHeight > 0) {
        (screenWidth.toFloat() / screenHeight.toFloat()).coerceIn(0.4f, 1.8f)
    } else {
        9f / 16f
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.medium
            )
            .aspectRatio(ratio),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "Captured screen frame",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val safeW = screenWidth.coerceAtLeast(1).toFloat()
                val safeH = screenHeight.coerceAtLeast(1).toFloat()

                actions.forEach { action ->
                    when (action.type) {
                        ActionType.TAP -> {
                            val cx = (action.x / safeW) * size.width
                            val cy = (action.y / safeH) * size.height
                            val center = Offset(cx, cy)
                            drawCircle(
                                color = primaryColor.copy(alpha = 0.25f),
                                radius = 22.dp.toPx(),
                                center = center
                            )
                            drawCircle(
                                color = primaryColor,
                                radius = 14.dp.toPx(),
                                center = center,
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            drawCircle(
                                color = tertiaryColor,
                                radius = 4.dp.toPx(),
                                center = center
                            )
                        }
                        ActionType.SWIPE -> {
                            val start = Offset(
                                (action.x1 / safeW) * size.width,
                                (action.y1 / safeH) * size.height
                            )
                            val end = Offset(
                                (action.x2 / safeW) * size.width,
                                (action.y2 / safeH) * size.height
                            )
                            drawLine(
                                color = secondaryColor,
                                start = start,
                                end = end,
                                strokeWidth = 3.dp.toPx()
                            )
                            drawCircle(
                                color = secondaryColor,
                                radius = 5.dp.toPx(),
                                center = start
                            )
                            drawCircle(
                                color = tertiaryColor,
                                radius = 6.dp.toPx(),
                                center = end
                            )
                        }
                        else -> Unit
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.ScreenshotMonitor,
                    contentDescription = "No captured screenshot yet",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "No frame yet",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
