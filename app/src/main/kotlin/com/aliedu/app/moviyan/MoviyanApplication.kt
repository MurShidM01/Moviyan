package com.aliedu.app.moviyan

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.data.repository.MediaRepository
import com.aliedu.app.moviyan.data.prefs.Store
import com.aliedu.app.moviyan.data.db.LibraryRepository
import com.aliedu.app.moviyan.data.db.MoviyanDatabase
import com.aliedu.app.moviyan.data.download.DownloadEngine
import com.aliedu.app.moviyan.data.download.toDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MoviyanApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Net.init(this)
        installImageLoader()
        container = AppContainer(this)
    }

    /**
     * Provider CDNs are picky about clients that do not look like the official app,
     * so every image request carries the same browser identity as the API calls.
     */
    private fun installImageLoader() {
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components {
                    add(
                        OkHttpNetworkFetcherFactory(
                            callFactory = { request ->
                                Net.client.newCall(
                                    request.newBuilder()
                                        .header("User-Agent", Net.BROWSER_UA)
                                        .header("Referer", "https://h5.aoneroom.com/")
                                        .build()
                                )
                            }
                        )
                    )
                }
                .crossfade(true)
                .build()
        }
    }
}

class AppContainer(application: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val store = Store(application)
    val db = MoviyanDatabase.build(application)
    val library = LibraryRepository(db)
    val repo = MediaRepository(store)
    val downloads = DownloadEngine(application, db.downloads(), scope) { row ->
        // A stored mirror URL can expire (MovieBox signs its links). Resolve
        // the same quality again so the download can pick up where it stopped.
        val details = row.toDetails()
        val bundle = repo.releases(details, row.season, row.episode)
        val release = row.releaseKey?.let { key ->
            bundle.releases.firstOrNull { it.key == key }
        } ?: bundle.releases.firstOrNull {
            it.quality == row.quality &&
                (it.season ?: 0) == row.season &&
                (it.episode ?: 0) == row.episode
        } ?: bundle.releases.firstOrNull { it.quality == row.quality }
        release?.let { repo.resolveForDownload(it, details) }
    }

    init {
        scope.launch {
            runCatching {
                val legacy = store.prefs.first()
                library.importLegacy(legacy)
                store.clearLegacy()
            }
        }
    }
}
