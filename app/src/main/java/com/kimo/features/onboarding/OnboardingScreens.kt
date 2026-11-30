package com.kimo.features.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelInstallStatus
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioModelCard
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioStepIndicator
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing

@Composable
fun OnboardingScreen(
    onGetStarted: () -> Unit,
    onExploreModels: () -> Unit
) {
    val stageBg = KimoDesign.colors.mediaStageBackground
    val stageOnSurface = KimoDesign.colors.mediaStageOnSurface
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(stageBg)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_onboarding_hero),
            contentDescription = stringResource(R.string.cd_onboarding_hero),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to stageBg.copy(alpha = 0.28f),
                        0.72f to stageBg.copy(alpha = 0.92f),
                        1.0f to stageBg
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = KimoSpacing.lg, vertical = KimoSpacing.md),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top step pill matching reference screen 1
            StudioStepIndicator(
                stepCount = 3,
                activeStep = 2,
                modifier = Modifier.padding(top = KimoSpacing.xs)
            )

            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = buildAnnotatedString {
                        append(stringResource(R.string.onboarding_title_prefix))
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append(stringResource(R.string.onboarding_title_highlight))
                        }
                        append(stringResource(R.string.onboarding_title_suffix))
                    },
                    style = MaterialTheme.typography.displaySmall,
                    color = stageOnSurface,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Text(
                    text = stringResource(R.string.onboarding_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = stageOnSurface.copy(alpha = 0.78f),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(KimoSpacing.lg))

                StudioPrimaryPillButton(
                    text = stringResource(R.string.onboarding_cta_primary),
                    onClick = onGetStarted,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "onboarding_get_started_button"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                TextButton(
                    onClick = onExploreModels,
                    modifier = Modifier.testTag("onboarding_explore_models_button")
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_cta_secondary),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ModelSetupScreen(
    starterModels: List<LocalModelSpec>,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = KimoSpacing.md)
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
            ) {
                StudioIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    onClick = onBack,
                    testTag = "model_setup_back_button"
                )
                Text(
                    text = stringResource(R.string.model_setup_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            Text(
                text = stringResource(R.string.model_setup_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(KimoSpacing.md))

            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Column {
                        Text(
                            text = "Estimated Starter Pack: ~99.1 MB",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Core editor, Auto Noise Clean DSP, and keyframes work immediately with 0 MB extra download.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
            ) {
                items(starterModels, key = { it.id }) { spec ->
                    StudioModelCard(
                        spec = spec,
                        status = ModelInstallStatus.NOT_DOWNLOADED,
                        onActionClick = onContinue
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))
            StudioPrimaryPillButton(
                text = stringResource(R.string.model_setup_continue),
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
                testTag = "model_setup_continue_button"
            )
            Spacer(modifier = Modifier.height(KimoSpacing.xs))
            TextButton(
                onClick = onContinue,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("model_setup_skip_button")
            ) {
                Text(
                    text = stringResource(R.string.model_setup_skip),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(KimoSpacing.sm))
        }
    }
}
