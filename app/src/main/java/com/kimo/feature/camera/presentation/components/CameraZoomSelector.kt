package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraZoomStop
import kotlin.math.abs

/**
 * Floating pill zoom selector mapped strictly to real CameraInfo zoom capabilities.
 */
@Composable
fun CameraZoomSelector(
    stops: List<CameraZoomStop>,
    currentZoom: Float,
    hapticsEnabled: Boolean,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (stops.isEmpty()) return
    val view = LocalView.current

    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.54f),
        modifier = modifier.testTag("camera_zoom_selector")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            stops.forEach { stop ->
                val isClosest = stops.minByOrNull { abs(it.ratio - currentZoom) } == stop
                val bgColor by animateColorAsState(
                    targetValue = if (isClosest) Color.White else Color.Transparent,
                    label = "zoom_stop_bg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isClosest) Color.Black else Color.White.copy(alpha = 0.85f),
                    label = "zoom_stop_fg"
                )

                val displayLabel = if (isClosest && abs(currentZoom - stop.ratio) >= 0.15f) {
                    String.format("%.1fx", currentZoom)
                } else {
                    stop.label
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(bgColor)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectZoom(stop.ratio)
                        }
                        .testTag("camera_zoom_stop_${stop.label}")
                ) {
                    Text(
                        text = displayLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        fontWeight = if (isClosest) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
