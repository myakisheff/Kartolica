package com.kartolika.app.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kartolika.app.di.ServiceLocator
import com.kartolika.app.domain.repository.AuthRepository
import com.kartolika.app.domain.repository.AuthSession
import com.kartolika.app.domain.repository.MapsRepository
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val mapsRepository: MapsRepository,
) : ViewModel() {

    /** Сессия из Supabase Auth: null — гость. */
    val session: StateFlow<AuthSession?> =
        authRepository.session.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Карт в локальной базе. */
    val mapsCount: StateFlow<Int> =
        mapsRepository.observeCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Карт без отложенных операций в очереди — считаем синхронизированными. */
    val syncedCount: StateFlow<Int> =
        mapsRepository.observeSyncedCount()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _info = MutableStateFlow<String?>(null)
    val info: StateFlow<String?> = _info.asStateFlow()

    fun signUp(email: String, password: String) {
        if (!validate(email, password)) return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            _info.value = null
            try {
                val loggedIn = authRepository.signUp(email.trim(), password)
                if (loggedIn) {
                    // Сессия получена сразу — UI переключится на профиль через sessionFlow
                } else {
                    _info.value = "Готово! Подтверди email по письму, затем войди."
                }
            } catch (e: RestException) {
                _error.value = "Не удалось зарегистрироваться: ${e.message}"
            } catch (e: Exception) {
                _error.value = "Не удалось зарегистрироваться. Проверь интернет и настройки Supabase."
            }
            _isLoading.value = false
        }
    }

    fun signIn(email: String, password: String) {
        if (!validate(email, password)) return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            _info.value = null
            try {
                authRepository.signIn(email.trim(), password)
                // Сессия обновится сама через sessionFlow
            } catch (e: RestException) {
                _error.value = "Не удалось войти. Проверь email, пароль и подтверждение почты."
            } catch (e: Exception) {
                _error.value = "Не удалось войти. Проверь интернет."
            }
            _isLoading.value = false
        }
    }

    fun signOut() {
        viewModelScope.launch {
            try {
                authRepository.signOut()
            } catch (e: Exception) {
                _error.value = "Не удалось выйти: ${e.message}"
            }
        }
    }

    fun clearMessages() {
        _error.value = null
        _info.value = null
    }

    private fun validate(email: String, password: String): Boolean {
        if (!email.contains("@") || email.trim().length < 5) {
            _error.value = "Введи корректный email"
            return false
        }
        if (password.length < 6) {
            _error.value = "Пароль — минимум 6 символов"
            return false
        }
        return true
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ProfileViewModel(
                    authRepository = ServiceLocator.authRepository,
                    mapsRepository = ServiceLocator.mapsRepository,
                ) as T
        }
    }
}