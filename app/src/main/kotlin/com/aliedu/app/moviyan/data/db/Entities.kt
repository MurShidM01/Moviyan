package com.aliedu.app.moviyan.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val key: String,
    val provider: String,
    val value: String,
    val title: String,
    val type: String,
    val year: String?,
    val poster: String?,
    val backdrop: String?,
    val rating: String?,
    val addedAt: Long,
    val genresJson: String = "[]",
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val key: String,
    val detailsJson: String,
    val season: Int,
    val episode: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Entity(tableName = "resume")
data class ResumeEntity(
    @PrimaryKey val key: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val mediaKey: String,
    /** Identity of the picked release, so a signed-URL refresh re-resolves the same file. */
    val releaseKey: String? = null,
    val detailsJson: String,
    val title: String,
    val poster: String?,
    val provider: String,
    val season: Int,
    val episode: Int,
    val quality: String?,
    val url: String,
    val headersJson: String,
    val subtitlesJson: String,
    val fileName: String,
    val filePath: String?,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val status: String,
    val error: String?,
    val createdAt: Long,
    val updatedAt: Long,
) {
    val progress: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
}
