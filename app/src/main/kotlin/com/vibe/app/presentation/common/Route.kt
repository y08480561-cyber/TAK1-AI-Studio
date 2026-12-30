package com.vibe.app.presentation.common

import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable
    data object Setup : Route

    @Serializable
    data object Home : Route

    @Serializable
    data class Workspace(val projectId: Long) : Route

    @Serializable
    data class Files(val projectId: Long) : Route

    @Serializable
    data class Diagnostics(val projectId: Long) : Route

    @Serializable
    data class PasteBuild(val projectId: Long? = null) : Route

    @Serializable
    data object Providers : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object About : Route
}
