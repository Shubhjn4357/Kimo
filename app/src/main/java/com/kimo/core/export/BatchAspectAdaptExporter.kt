package com.kimo.core.export

import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorProject
import com.kimo.core.translation.SubtitleDisplayMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class BatchExportOutputItem(
    val aspectRatio: AspectRatioPreset,
    val outputFilePath: String,
    val fileSizeBytes: Long,
    val savedToGallery: Boolean
)

sealed interface BatchExportState {
    data object Idle : BatchExportState
    data class Running(
        val currentIndex: Int,
        val totalCount: Int,
        val currentRatio: AspectRatioPreset,
        val currentProgressPercent: Int,
        val completedItems: List<BatchExportOutputItem>
    ) : BatchExportState

    data class Completed(
        val outputs: List<BatchExportOutputItem>
    ) : BatchExportState

    data class Failed(
        val message: String,
        val completedItems: List<BatchExportOutputItem>
    ) : BatchExportState
}

/**
 * Multi-ratio sequential batch exporter with automatic subject-safe reframing and
 * behind-subject typography / subtitle layout adaptation across 9:16, 1:1, 4:5, and 16:9.
 */
class BatchAspectAdaptExporter(
    private val basicMediaExporter: BasicMediaExporter
) {
    private val _state = MutableStateFlow<BatchExportState>(BatchExportState.Idle)
    val state: StateFlow<BatchExportState> = _state.asStateFlow()

    private var batchJob: Job? = null

    fun startBatchExport(
        project: EditorProject,
        ratios: List<AspectRatioPreset>,
        baseProfile: ExportRenderProfile,
        missingAssetIds: Set<String>,
        subtitleDisplayMode: SubtitleDisplayMode,
        scope: CoroutineScope,
        onCompleteAll: (List<BatchExportOutputItem>) -> Unit = {}
    ) {
        val uniqueRatios = ratios.distinct()
        if (uniqueRatios.isEmpty()) return
        val batchDiskCheck = basicMediaExporter.checkDiskSpaceForProfile(
            project = project,
            profile = baseProfile,
            clipCountMultiplier = uniqueRatios.size
        )
        if (!batchDiskCheck.hasEnoughSpace) {
            _state.value = BatchExportState.Failed(
                message = batchDiskCheck.failureMessage(),
                completedItems = emptyList()
            )
            return
        }
        batchJob?.cancel()
        batchJob = scope.launch {
            val completed = mutableListOf<BatchExportOutputItem>()
            try {
                uniqueRatios.forEachIndexed { idx, ratio ->
                    _state.value = BatchExportState.Running(
                        currentIndex = idx + 1,
                        totalCount = uniqueRatios.size,
                        currentRatio = ratio,
                        currentProgressPercent = 0,
                        completedItems = completed.toList()
                    )

                    val adaptedProject = adaptProjectForAspectRatio(project, ratio)
                    val ratioProfile = baseProfile.copy(aspectRatioOverride = ratio)

                    basicMediaExporter.resetState()
                    basicMediaExporter.startExport(
                        project = adaptedProject,
                        missingAssetIds = missingAssetIds,
                        scope = this,
                        subtitleDisplayMode = subtitleDisplayMode,
                        profile = ratioProfile
                    )

                    val progressMirrorJob = launch {
                        basicMediaExporter.exportState.collect { st ->
                            if (st is ExportState.Exporting) {
                                _state.value = BatchExportState.Running(
                                    currentIndex = idx + 1,
                                    totalCount = uniqueRatios.size,
                                    currentRatio = ratio,
                                    currentProgressPercent = st.progressPercent,
                                    completedItems = completed.toList()
                                )
                            }
                        }
                    }

                    val terminal = basicMediaExporter.exportState.first { st ->
                        st is ExportState.Completed ||
                            st is ExportState.Failed ||
                            st is ExportState.Cancelled
                    }
                    progressMirrorJob.cancel()

                    when (terminal) {
                        is ExportState.Completed -> {
                            completed += BatchExportOutputItem(
                                aspectRatio = ratio,
                                outputFilePath = terminal.outputFilePath,
                                fileSizeBytes = terminal.fileSizeBytes,
                                savedToGallery = terminal.savedToGallery
                            )
                        }
                        is ExportState.Cancelled -> {
                            _state.value = BatchExportState.Idle
                            return@launch
                        }
                        is ExportState.Failed -> {
                            _state.value = BatchExportState.Failed(
                                message = "Failed on ${ratio.label}: ${terminal.message}",
                                completedItems = completed.toList()
                            )
                            return@launch
                        }
                        else -> Unit
                    }
                }
                _state.value = BatchExportState.Completed(outputs = completed.toList())
                onCompleteAll(completed.toList())
            } catch (e: CancellationException) {
                basicMediaExporter.cancelExport()
                _state.value = BatchExportState.Idle
                throw e
            } catch (e: Exception) {
                _state.value = BatchExportState.Failed(
                    message = e.localizedMessage ?: "Batch export stopped unexpectedly.",
                    completedItems = completed.toList()
                )
            }
        }
    }

    fun cancelBatchExport() {
        batchJob?.cancel()
        batchJob = null
        basicMediaExporter.cancelExport()
        _state.value = BatchExportState.Idle
    }

    fun resetState() {
        _state.value = BatchExportState.Idle
    }

    companion object {
        fun adaptProjectForAspectRatio(
            project: EditorProject,
            targetAspect: AspectRatioPreset
        ): EditorProject {
            val adaptDepth: (com.kimo.core.model.DepthTypographySpec) -> com.kimo.core.model.DepthTypographySpec = { d ->
                when (targetAspect) {
                    AspectRatioPreset.LANDSCAPE_16_9 -> d.copy(
                        verticalBias = d.verticalBias.coerceIn(0.24f, 0.56f),
                        scaleFactor = (d.scaleFactor * 0.78f).coerceIn(0.65f, 1.35f)
                    )
                    AspectRatioPreset.LANDSCAPE_4_3 -> d.copy(
                        verticalBias = d.verticalBias.coerceIn(0.22f, 0.58f),
                        scaleFactor = (d.scaleFactor * 0.84f).coerceIn(0.66f, 1.40f)
                    )
                    AspectRatioPreset.SQUARE_1_1 -> d.copy(
                        verticalBias = d.verticalBias.coerceIn(0.22f, 0.62f),
                        scaleFactor = (d.scaleFactor * 0.90f).coerceIn(0.68f, 1.45f)
                    )
                    AspectRatioPreset.SOCIAL_4_5,
                    AspectRatioPreset.PORTRAIT_3_4 -> d.copy(
                        verticalBias = d.verticalBias.coerceIn(0.20f, 0.68f),
                        scaleFactor = (d.scaleFactor * 0.94f).coerceIn(0.70f, 1.50f)
                    )
                    AspectRatioPreset.PORTRAIT_9_16,
                    AspectRatioPreset.CUSTOM -> d
                }
            }
            val adaptedDepth = adaptDepth(project.depthTypography)
            val adaptedDepthItems = project.depthTypographyItems.map(adaptDepth)

            val baseSub = project.subtitleStyle
            val adaptedSub = when (targetAspect) {
                AspectRatioPreset.LANDSCAPE_16_9 -> baseSub.copy(
                    fontSizeSp = (baseSub.fontSizeSp * 0.88f).coerceIn(14f, 44f),
                    verticalPosition = baseSub.verticalPosition.coerceIn(0.14f, 0.86f)
                )
                AspectRatioPreset.SQUARE_1_1 -> baseSub.copy(
                    verticalPosition = baseSub.verticalPosition.coerceIn(0.14f, 0.86f)
                )
                else -> baseSub
            }

            return project.copy(
                name = "${project.name}_${targetAspect.label.replace(":", "x")}",
                aspectRatio = targetAspect,
                width = targetAspect.width,
                height = targetAspect.height,
                depthTypography = adaptedDepth,
                depthTypographyItems = adaptedDepthItems,
                subtitleStyle = adaptedSub
            )
        }
    }
}
