package com.aliedu.app.moviyan.ui.state

/** What the GitHub release probe found, if anything. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState

    /** Repository's newest release is the build the viewer is running. */
    data class Current(val version: String) : UpdateState

    /** A newer tag exists; updates are opened on GitHub in the browser. */
    data class Available(
        val version: String,
        val url: String,
        /** Release notes for this version, in Markdown. */
        val notes: String? = null,
        val publishedAt: String? = null,
    ) : UpdateState

    /** Repository is reachable but nothing has been published yet. */
    data object NoReleases : UpdateState

    /** Offline, rate limited or the repository can't be reached. */
    data object Unavailable : UpdateState
}
