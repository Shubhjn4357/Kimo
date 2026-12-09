package com.kimo.core.version

import com.kimo.BuildConfig

data class ChangelogReleaseEntry(
    val tag: String,
    val title: String,
    val dateLabel: String,
    val highlights: List<String>
)

object AppChangelog {
    val historicalEntries: List<ChangelogReleaseEntry> = listOf(
        ChangelogReleaseEntry(
            tag = "v1.0.43",
            title = "Camera Guardrails, Stacked Settings & Smooth Studio Performance",
            dateLabel = "Baseline Release",
            highlights = listOf(
                "Camera Conflict Guard automatically resolves incompatible LUT, Filter, Effect, Green Screen, and Action/Dual mode combinations with clear status feedback.",
                "Curved Zoom Crescent Pill follows the shutter arc, Effects moved to the left Camera Tool Rail, and Top-Right Ghost icons stay strictly capped at 3 actions.",
                "Isolated camera telemetry streams (horizon tilt, live audio meter, histogram) & double-buffered bitmap tiles cut viewfinder recomposition jitter.",
                "Hierarchical Settings hub with Category > Sub-page > Option stack, visual Creator Workflow profile previews, curated 6-color palette, and built-in Changelog.",
                "Home LazyColumn feed with one-tap Send-to-Teleprompter & Studio Editor 60fps audio sync, downsampled filmstrip tiles, anchored zoom, Snap/Ripple toggles, and Hold-to-Compare."
            )
        ),
        ChangelogReleaseEntry(
            tag = "v1.0.42",
            title = "Multi-Panel Dual Camera, 33 Frames Deck & Dynamic Location/Time HUD",
            dateLabel = "Camera & Frames",
            highlights = listOf(
                "Expanded 2-panel, 3-panel, and 4-panel Dual Camera grids with draggable dividers and pinch/zoom/rotate gesture support.",
                "Full-screen live 33-frame selector deck with clock, location telemetry stamps, film borders, and customizable frame attributes.",
                "Isolated pipeline loading so each camera mode only activates the GPU shaders and analyzers it requires."
            )
        ),
        ChangelogReleaseEntry(
            tag = "v1.0.41",
            title = "540p Editing Proxies, Pro Camera C1-C3 Presets & Timeline Keyframes",
            dateLabel = "Editor & Camera",
            highlights = listOf(
                "Hardware 540p editing proxies keep timeline scrubbing smooth while exporting untouched full-resolution originals.",
                "Custom C1–C3 Pro Camera preset slots with backup/restore JSON export and device hardware diagnostics."
            )
        )
    )

    fun buildChangelogForCurrentRelease(
        currentTag: String = BuildConfig.GIT_TAG_REF
    ): List<ChangelogReleaseEntry> {
        val exactMatch = historicalEntries.any { it.tag.equals(currentTag, ignoreCase = true) }
        if (exactMatch) return historicalEntries
        val currentBuildEntry = ChangelogReleaseEntry(
            tag = currentTag,
            title = "Incremental Release Build ($currentTag)",
            dateLabel = "Current Build • Code ${BuildConfig.VERSION_CODE}",
            highlights = listOf(
                "Auto-incremented build aligned with Gradle packaging & Git release tag $currentTag.",
                "Includes all performance, camera conflict-guard, hierarchical Settings, and editor updates from v1.0.43."
            )
        )
        return listOf(currentBuildEntry) + historicalEntries
    }
}
