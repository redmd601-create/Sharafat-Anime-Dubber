package com.example.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnimeRepository
import com.example.data.network.HostBlockedException
import com.example.model.PingDiagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Immutable
data class AuthFormState(
    val loading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null,
    val hostBlocked: Boolean = false,
)

class AccountViewModel(private val repo: AnimeRepository) : ViewModel() {
  private val _authState = MutableStateFlow(AuthFormState())
  val authState: StateFlow<AuthFormState> = _authState.asStateFlow()

  private val _diagLoading = MutableStateFlow(false)
  val diagLoading: StateFlow<Boolean> = _diagLoading.asStateFlow()

  private val _diagResult = MutableStateFlow<PingDiagnostics?>(null)
  val diagResult: StateFlow<PingDiagnostics?> = _diagResult.asStateFlow()

  fun clearMessages() {
    _authState.value = AuthFormState()
  }

  fun login(email: String, password: String) {
    if (email.isBlank() || !email.contains("@")) {
      _authState.value = AuthFormState(error = "Enter a valid email address.")
      return
    }
    if (password.isBlank()) {
      _authState.value = AuthFormState(error = "Enter your password.")
      return
    }
    viewModelScope.launch {
      _authState.value = AuthFormState(loading = true)
      try {
        repo.login(email, password)
        _authState.value = AuthFormState(successMessage = "Welcome back!")
      } catch (_: HostBlockedException) {
        _authState.value = AuthFormState(hostBlocked = true)
      } catch (e: Exception) {
        _authState.value = AuthFormState(error = e.message ?: "Login failed")
      }
    }
  }

  fun register(name: String, email: String, password: String) {
    if (name.trim().length < 2) {
      _authState.value = AuthFormState(error = "Enter your display name (at least 2 characters).")
      return
    }
    if (email.isBlank() || !email.contains("@")) {
      _authState.value = AuthFormState(error = "Enter a valid email address.")
      return
    }
    if (password.length < 6) {
      _authState.value = AuthFormState(error = "Password must be at least 6 characters.")
      return
    }
    viewModelScope.launch {
      _authState.value = AuthFormState(loading = true)
      try {
        repo.register(name, email, password)
        _authState.value = AuthFormState(successMessage = "Account created!")
      } catch (_: HostBlockedException) {
        _authState.value = AuthFormState(hostBlocked = true)
      } catch (e: Exception) {
        _authState.value = AuthFormState(error = e.message ?: "Sign up failed")
      }
    }
  }

  fun updateName(newName: String, onDone: (Boolean, String) -> Unit) {
    if (newName.trim().length < 2) {
      onDone(false, "Name must be at least 2 characters.")
      return
    }
    viewModelScope.launch {
      try {
        repo.updateName(newName)
        onDone(true, "Name updated.")
      } catch (e: Exception) {
        onDone(false, e.message ?: "Could not update name.")
      }
    }
  }

  fun updatePassword(oldPass: String, newPass: String, onDone: (Boolean, String) -> Unit) {
    if (oldPass.isBlank() || newPass.length < 6) {
      onDone(false, "New password must be at least 6 characters.")
      return
    }
    viewModelScope.launch {
      try {
        repo.updatePassword(oldPass, newPass)
        onDone(true, "Password updated.")
      } catch (e: Exception) {
        onDone(false, e.message ?: "Could not update password.")
      }
    }
  }

  fun logout() {
    viewModelScope.launch {
      repo.logout()
      _authState.value = AuthFormState()
    }
  }

  fun runDiagnostics() {
    viewModelScope.launch {
      _diagLoading.value = true
      _diagResult.value = repo.pingDiagnostics()
      _diagLoading.value = false
    }
  }
}
