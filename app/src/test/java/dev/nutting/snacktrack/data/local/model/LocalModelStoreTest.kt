package dev.nutting.snacktrack.data.local.model

import android.app.Application
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LocalModelStoreTest {

    private lateinit var store: LocalModelStore

    private fun testModel(id: String = "test-model-1") = LocalModel(
        id = id,
        name = "Test Model",
        parameterCount = "7B",
        quantization = "Q4_K_M",
        modelFileName = "model.gguf",
        projectorFileName = "projector.gguf",
        modelSizeBytes = 4_000_000_000,
        projectorSizeBytes = 500_000_000,
    )

    @Before
    fun setup() {
        val app: Application = RuntimeEnvironment.getApplication()
        store = LocalModelStore(app)
    }

    /**
     * Exercises the full CRUD lifecycle: save, read, update, delete.
     * Uses a single test to avoid DataStore singleton state leaking between tests.
     */
    @Test
    fun `given model store when full lifecycle exercised then CRUD operations work correctly`() = runTest {
        // Save a model and verify it appears
        val model = testModel("lifecycle-1")
        store.save(model)

        val retrieved = store.getById("lifecycle-1")
        assertEquals(model, retrieved)

        // Save a second model
        store.save(testModel("lifecycle-2"))
        val allModels = store.models.first()
        assertTrue(allModels.any { it.id == "lifecycle-1" })
        assertTrue(allModels.any { it.id == "lifecycle-2" })

        // Update existing model by saving with same ID
        store.save(model.copy(name = "Updated Name"))
        val updated = store.getById("lifecycle-1")!!
        assertEquals("Updated Name", updated.name)

        // Update status
        store.updateStatus("lifecycle-1", DownloadStatus.DOWNLOADING, 2_000_000_000)
        val downloading = store.getById("lifecycle-1")!!
        assertEquals(DownloadStatus.DOWNLOADING, downloading.downloadStatus)
        assertEquals(2_000_000_000L, downloading.downloadedBytes)

        // Delete model
        store.delete("lifecycle-1")
        assertNull(store.getById("lifecycle-1"))

        // Other model still exists
        val remaining = store.getById("lifecycle-2")
        assertEquals("lifecycle-2", remaining?.id)

        // Clean up
        store.delete("lifecycle-2")
    }

    @Test
    fun `given nonexistent model when getById called then returns null`() = runTest {
        val result = store.getById("nonexistent-id-12345")
        assertNull(result)
    }

    @Test
    fun `given nonexistent model when updateStatus called then no error thrown`() = runTest {
        // Should silently do nothing
        store.updateStatus("nonexistent-id-12345", DownloadStatus.COMPLETE, 100)
    }
}
