package com.aliedu.app.moviyan.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.prefs.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MediaRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun repository(): MediaRepository {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temp.root, "repo.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        val store = Store(dataStore)
        // The repository does not retain the scope; cancel it after creation
        // is not safe while the store could be used, so keep a repository that
        // only exercises provider lookup.
        scope.cancel()
        return MediaRepository(store)
    }

    @Test
    fun localKindFailsWithReadableMessage() {
        val repo = repository()
        val failure = runCatching { repo.provider(ProviderKind.LOCAL) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals("No provider for On this device", failure?.message)
    }

    @Test
    fun networkAndAddonProviderKindsResolve() {
        val repo = repository()
        assertNotNull(repo.provider(ProviderKind.MOVIEBOX))
        assertNotNull(repo.provider(ProviderKind.FOURKHDHUB))
        assertNotNull(repo.provider(ProviderKind.CINEMETA))
        assertEquals(ProviderKind.ADDONS, repo.provider(ProviderKind.ADDONS).kind)
    }
}
