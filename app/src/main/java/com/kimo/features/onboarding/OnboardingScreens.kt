package com.kimo.features.onboarding
import com.kimo.core.ui.icons.AppIcons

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
import kotlinx.coroutines.launch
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
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 3 })

    val pages = androidx.compose.runtime.remember {
        listOf(
            Triple(
                R.drawable.img_onboarding_hero,
                "Create" to " Without Limits",
                "Edit video, captions, and color grading offline on your device."
            ),
            Triple(
                R.drawable.img_onboarding_pose_camera,
                "Pro Camera" to " Built In",
                "Live filters, smooth arc zoom, teleprompter, and crisp audio."
            ),
            Triple(
                R.drawable.img_onboarding_pose_effects,
                "Studio Effects" to " In One Tap",
                "Apply curves, Da Vinci color wheels, music, and export in 4K."
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(stageBg)
    ) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("onboarding_pager")
        ) { pageIdx ->
            val (drawableRes, _, _) = pages[pageIdx]
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = stringResource(R.string.cd_onboarding_hero),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(stageBg.copy(alpha = 0.22f))
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = KimoSpacing.lg, vertical = KimoSpacing.md),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = KimoSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(56.dp))
                StudioStepIndicator(
                    stepCount = 3,
                    activeStep = pagerState.currentPage
                )
                if (pagerState.currentPage < 2) {
                    TextButton(
                        onClick = onGetStarted,
                        modifier = Modifier.testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = "Skip",
                            style = MaterialTheme.typography.labelLarge,
                            color = stageOnSurface.copy(alpha = 0.85f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(56.dp))
                }
            }

            val (_, titlePair, subtitleText) = pages[pagerState.currentPage]
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
                    .background(stageBg.copy(alpha = 0.90f))
                    .padding(KimoSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append(titlePair.first)
                        }
                        append(titlePair.second)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = stageOnSurface,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = stageOnSurface.copy(alpha = 0.78f),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(KimoSpacing.md))

                val isLastPage = pagerState.currentPage == 2
                StudioPrimaryPillButton(
                    text = if (isLastPage) stringResource(R.string.onboarding_cta_primary) else "Next",
                    onClick = {
                        if (isLastPage) {
                            onGetStarted()
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "onboarding_get_started_button"
                )
                if (isLastPage) {
                    Spacer(modifier = Modifier.height(KimoSpacing.xs))
                    TextButton(
                        onClick = onExploreModels,
                        modifier = Modifier.testTag("onboarding_explore_models_button")
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_cta_secondary),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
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
                    icon = AppIcons.Back,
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
                        imageVector = AppIcons.CheckCircleFilled,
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
