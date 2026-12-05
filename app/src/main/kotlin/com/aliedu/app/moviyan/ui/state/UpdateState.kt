package com.aliedu.app.moviyan.ui.state

import com.aliedu.app.moviyan.core.Updates
import java.io.File

/** What the GitHub release probe found, if anything. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState

    /** Repository's newest release is the build the viewer is running. */
    data class Current(val version: String) : UpdateState

    /** A newer tag exists; [apk] is the asset that matches this device. */
    data class Available(
        val version: String,
        val url: String,
        val apk: Updates.Asset? = null,
        /** Release notes for this version, in Markdown. */
        val notes: String? = null,
        val publishedAt: String? = null,
    ) : UpdateState

    /** Repository is reachable but nothing has been published yet. */
    data object NoReleases : UpdateState

    /** Offline, rate limited or the repository can't be reached. */
    data object Unavailable : UpdateState
}

/** Progress of the in-app update download. */
sealed interface UpdateDownload {
    data object Idle : UpdateDownload

    data class Downloading(
        val version: String,
        val fraction: Float,
        val received: Long,
        val total: Long,
    ) : UpdateDownload

    data class Ready(val version: String, val file: File) : UpdateDownload

    data class Failed(val version: String, val message: String) : UpdateDownload
}
