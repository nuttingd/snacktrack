package dev.nutting.snacktrack.ui.settings

import dev.nutting.snacktrack.data.remote.ApiException
import dev.nutting.snacktrack.data.remote.LlmApiClient
import dev.nutting.snacktrack.data.remote.model.ModelInfo
import dev.nutting.snacktrack.data.preferences.ApiKeyStore
import dev.nutting.snacktrack.data.preferences.ServerConfigDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `given no server configured when user enters valid url and connects then models are fetched`() = runTest(testDispatcher) {
        val fakeClient = object : LlmApiClient() {
            override suspend fun fetchModels(baseUrl: String, apiKey: String?, timeoutSeconds: Long): List<ModelInfo> {
                return listOf(
                    ModelInfo(id = "llava", ownedBy = "library"),
                    ModelInfo(id = "gpt-4o", ownedBy = "openai"),
                )
            }
        }
        val viewModel = createViewModel(fakeClient)
        advanceUntilIdle()

        viewModel.updateBaseUrl("http://localhost:11434")
        viewModel.connect()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(2, state.modelList.size)
        assertEquals("llava", state.modelList[0].id)
        assertNull(state.errorMessage)
    }

    @Test
    fun `given invalid url when user connects then error is displayed`() = runTest(testDispatcher) {
        val fakeClient = object : LlmApiClient() {
            override suspend fun fetchModels(baseUrl: String, apiKey: String?, timeoutSeconds: Long): List<ModelInfo> {
                throw ApiException.ConnectionRefused("invalid-host")
            }
        }
        val viewModel = createViewModel(fakeClient)
        advanceUntilIdle()

        viewModel.updateBaseUrl("http://invalid-host:1234")
        viewModel.connect()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.modelList.isEmpty())
        assertNotNull(state.errorMessage)
    }

    @Test
    fun `given server configured when user selects model then model is persisted`() = runTest(testDispatcher) {
        val fakeClient = object : LlmApiClient() {
            override suspend fun fetchModels(baseUrl: String, apiKey: String?, timeoutSeconds: Long): List<ModelInfo> {
                return listOf(ModelInfo(id = "llava", ownedBy = "library"))
            }
        }
        val viewModel = createViewModel(fakeClient)
        advanceUntilIdle()

        viewModel.updateBaseUrl("http://localhost:11434")
        viewModel.connect()
        advanceUntilIdle()

        viewModel.selectModel("llava")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("llava", state.selectedModel)
    }

    private fun createViewModel(llmApiClient: LlmApiClient): SettingsViewModel {
        val context = RuntimeEnvironment.getApplication()
        return SettingsViewModel(
            serverConfigDataStore = ServerConfigDataStore(context),
            encryptedDataStore = FakeApiKeyStore(),
            llmApiClient = llmApiClient,
        )
    }
}

private class FakeApiKeyStore : ApiKeyStore {
    private val _apiKey = MutableStateFlow<String?>(null)

    override suspend fun saveApiKey(apiKey: String) {
        _apiKey.value = apiKey
    }

    override fun getApiKey(): Flow<String?> = _apiKey

    override suspend fun deleteApiKey() {
        _apiKey.value = null
    }
}
