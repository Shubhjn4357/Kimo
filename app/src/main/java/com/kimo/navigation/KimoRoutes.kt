package com.kimo.navigation

import kotlinx.serialization.Serializable

@Serializable
data object OnboardingRoute

@Serializable
data object ModelSetupRoute

@Serializable
data object IdeasRoute

@Serializable
data object CameraCreateRoute

@Serializable
data object SavedRoute

@Serializable
data object CameraSettingsRoute

@Serializable
data object HomeRoute

@Serializable
data object ProjectsRoute

@Serializable
data object TemplatesRoute

@Serializable
data object ModelsRoute

@Serializable
data object SettingsRoute

@Serializable
data object ClipStudioRoute

@Serializable
data class StudioRoute(val projectId: String)

@Serializable
data class ThumbnailStudioRoute(val projectId: String, val playheadUs: Long = 0L)

@Serializable
data object HelpRoute

@Serializable
data object AboutRoute

@Serializable
data object TermsOfUseRoute

@Serializable
data object ThirdPartyNoticesRoute

@Serializable
data object PrivacyPolicyRoute
