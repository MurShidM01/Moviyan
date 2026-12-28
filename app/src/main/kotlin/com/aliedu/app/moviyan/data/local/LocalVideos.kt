package com.aliedu.app.moviyan.data.local

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.PlaybackSource
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * A video that already lives on the phone, surfaced from MediaStore so the app
 * can play it with the same player as everything else.
 */
data class LocalVideo(
    val id: Long,
    val uri: String,
    val title: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val folder: String?,
    val mimeType: String?,
) {
    fun details(): MediaDetails = MediaDetails(
        id = MediaId(ProviderKind.LOCAL, uri),
        title = title,
        type = MediaType.MOVIE,
        duration = durationMs.takeIf { it > 0 }?.let { clock(it) },
    )

    fun release(): Release = Release(
        provider = ProviderKind.LOCAL,
        filename = title,
        sizeBytes = sizeBytes,
    )

    fun source(): PlaybackSource = PlaybackSource(
        url = uri,
        label = "On this device",
        mimeHint = mimeType,
    )

    companion object {
        fun clock(ms: Long): String {
            val total = ms / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            else String.format(Locale.US, "%d:%02d", m, s)
        }
    }
}

object LocalVideos {

    /** Permissions the current platform needs before MediaStore will answer. */
    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasPermission(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            granted(context, Manifest.permission.READ_MEDIA_VIDEO) ||
                granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            granted(context, Manifest.permission.READ_MEDIA_VIDEO)
        else -> granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /**
     * False once Android will no longer show the permission prompt ("don't
     * ask again" / repeated denial), in which case the caller must send the
     * viewer to app settings.
     */
    fun canRequestPermission(context: Context): Boolean {
        val activity = context as? Activity ?: return true
        return permissions().any { permission ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        }
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    suspend fun query(context: Context): List<LocalVideo> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }
        }.toTypedArray()

        val videos = mutableListOf<LocalVideo>()
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Video.Media.SIZE} > 0",
            null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val folderCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                cursor.getColumnIndex(MediaStore.Video.Media.DATA)
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "Video"
                val folder = if (folderCol >= 0) cursor.getString(folderCol) else null
                videos += LocalVideo(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id).toString(),
                    title = name.substringBeforeLast('.', name).ifBlank { name },
                    durationMs = cursor.getLong(durationCol).coerceAtLeast(0),
                    sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0),
                    folder = folderLabel(folder),
                    mimeType = cursor.getString(mimeCol),
                )
            }
        }
        videos
    }

    private fun folderLabel(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trimEnd('/')
        val name = when {
            // Pre-Q returns an absolute file path in DATA, so the folder is the
            // parent; Q+ returns a RELATIVE_PATH such as "Movies/Moviyan/".
            trimmed.startsWith("/") -> File(trimmed).parentFile?.name
            trimmed.contains('/') -> trimmed.substringAfterLast('/')
            else -> trimmed
        }
        return name?.takeIf { it.isNotBlank() }
    }
}
