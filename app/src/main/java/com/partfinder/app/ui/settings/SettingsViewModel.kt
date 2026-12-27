package com.partfinder.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.partfinder.app.data.local.ApiCredentialsStore
import com.partfinder.app.data.local.ApiSettings
import com.partfinder.app.data.local.DataSourceMode
import com.partfinder.app.data.repository.DirectPartRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val draft: ApiSettings = ApiSettings(),
    val isTesting: Boolean = false,
    val testResult: String? = null,
    val savedMessage: String? = null,
)

class SettingsViewModel(
    private val credentialsStore: ApiCredentialsStore,
    private val directPartRepository: DirectPartRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(draft = credentialsStore.settings.value),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun setMode(mode: DataSourceMode) {
        _uiState.update { state ->
            val updated = state.draft.copy(mode = mode)
            credentialsStore.save(updated)
            state.copy(draft = updated, savedMessage = "Switched to ${mode.displayName}")
        }
    }

    fun onDigiKeyClientIdChange(value: String) {
        _uiState.update { it.copy(draft = it.draft.copy(digiKeyClientId = value)) }
    }

    fun onDigiKeyClientSecretChange(value: String) {
        _uiState.update { it.copy(draft = it.draft.copy(digiKeyClientSecret = value)) }
    }

    fun onDigiKeySandboxChange(enabled: Boolean) {
        _uiState.update { it.copy(draft = it.draft.copy(digiKeyUseSandbox = enabled)) }
    }

    fun onMouserApiKeyChange(value: String) {
        _uiState.update { it.copy(draft = it.draft.copy(mouserApiKey = value)) }
    }

    fun onProxyBaseUrlChange(value: String) {
        _uiState.update { it.copy(draft = it.draft.copy(proxyBaseUrl = value)) }
    }

    fun saveSettings() {
        credentialsStore.save(_uiState.value.draft)
        _uiState.update {
            it.copy(
                draft = credentialsStore.settings.value,
                savedMessage = "API settings saved on device.",
            )
        }
    }

    fun testDirectConnection() {
        credentialsStore.save(_uiState.value.draft)
        viewModelScope.launch {
            _uiState.update { it.copy(isTesting = true, testResult = null) }
            val result = directPartRepository.testConnection()
            _uiState.update { it.copy(isTesting = false, testResult = result) }
        }
    }

    fun clearSavedMessage() {
        _uiState.update { it.copy(savedMessage = null) }
    }

    class Factory(
        private val credentialsStore: ApiCredentialsStore,
        private val directPartRepository: DirectPartRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(credentialsStore, directPartRepository) as T
    }
}
