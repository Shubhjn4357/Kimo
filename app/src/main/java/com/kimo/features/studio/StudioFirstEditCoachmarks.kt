package com.kimo.features.studio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics

private data class CoachmarkStep(
    val badge: String,
    val title: String,
    val hint: String,
    val icon: ImageVector,
    val accentColor: Color
)

private val StudioCoachmarkSteps = listOf(
    CoachmarkStep(
        badge = "STEP 1 OF 3 • TIMELINE",
        title = "Scrub, tap clips & snap to beats",
        hint = "Drag the top ruler to scrub smoothly. Tap any clip to trim, split, or snap cuts to golden beat pins.",
        icon = AudioIcons.Waveform,
        accentColor = Color(0xFF38BDF8)
    ),
    CoachmarkStep(
        badge = "STEP 2 OF 3 • AI STUDIO",
        title = "One-tap AI edits & cutout titles",
        hint = "Use AI Studio to auto-cut highlights, add behind-subject typography, polish captions, or generate cutout covers.",
        icon = AppIcons.Sparkle,
        accentColor = Color(0xFFA78BFA)
    ),
    CoachmarkStep(
        badge = "STEP 3 OF 3 • WORKSPACE",
        title = "Switch Simple or Pro mode anytime",
        hint = "Use Simple mode for fast everyday reels, or Pro mode for keyframes, curves, scopes, masks & compound clips.",
        icon = EditorIcons.Tune,
        accentColor = Color(0xFF34D399)
    )
)

/**
 * Lightweight, non-blocking 10-second interactive first-edit guide floating above the studio dock.
 */
@Composable
fun StudioFirstEditCoachmarkOverlay(
    visible: Boolean,
    simpleStudioMode: Boolean,
    hapticsEnabled: Boolean,
    onSelectSimpleMode: (Boolean) -> Unit,
    onDismissComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var stepIndex by rememberSaveable(visible) { mutableIntStateOf(0) }
    val pulseTransition = rememberInfiniteTransition(label = "coachmark_pulse")
    val iconPulse by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "coachmark_icon_pulse"
    )

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            initialOffsetY = { it / 3 }
        ) + fadeIn(tween(220)),
        exit = slideOutVertically(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            targetOffsetY = { it / 3 }
        ) + fadeOut(tween(180)),
        modifier = modifier
    ) {
        val currentStep = StudioCoachmarkSteps[stepIndex.coerceIn(0, StudioCoachmarkSteps.lastIndex)]
        val isLastStep = stepIndex >= StudioCoachmarkSteps.lastIndex

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xF012161F),
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        currentStep.accentColor.copy(alpha = 0.65f),
                        Color.White.copy(alpha = 0.14f)
                    )
                )
            ),
            shadowElevation = 12.dp,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .testTag("studio_first_edit_coachmark")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = currentStep.badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = currentStep.accentColor
                    )
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDismissComplete()
                        },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 28.dp)
                            .testTag("coachmark_skip_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Skip",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = currentStep,
                    transitionSpec = {
                        (slideInHorizontally { it / 4 } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally { -it / 4 } + fadeOut(tween(140)))
                    },
                    label = "coachmark_step_content"
                ) { step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(step.accentColor.copy(alpha = 0.18f))
                        ) {
                            Icon(
                                imageVector = step.icon,
                                contentDescription = step.title,
                                tint = step.accentColor,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconPulse
                                        scaleY = iconPulse
                                    }
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = step.hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Animated step indicator dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioCoachmarkSteps.indices.forEach { idx ->
                            val dotW by animateDpAsState(
                                targetValue = if (idx == stepIndex) 18.dp else 6.dp,
                                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                                label = "coachmark_dot_$idx"
                            )
                            Box(
                                modifier = Modifier
                                    .width(dotW)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (idx == stepIndex) currentStep.accentColor
                                        else Color.White.copy(alpha = 0.24f)
                                    )
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isLastStep) {
                            Surface(
                                onClick = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    onSelectSimpleMode(!simpleStudioMode)
                                    onDismissComplete()
                                },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .testTag("coachmark_try_mode_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (simpleStudioMode) "Use Pro Mode" else "Try Simple Mode",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                if (isLastStep) {
                                    onDismissComplete()
                                } else {
                                    stepIndex += 1
                                }
                            },
                            shape = CircleShape,
                            color = currentStep.accentColor,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("coachmark_next_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isLastStep) "Start Editing" else "Next",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0A0D14)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
