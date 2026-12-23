package com.example.taskmanager_051.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.taskmanager_051.data.AuthSession
import com.example.taskmanager_051.data.Category
import com.example.taskmanager_051.data.DataStoreSettings
import com.example.taskmanager_051.data.Repository
import com.example.taskmanager_051.data.TaskWithDetails
import com.example.taskmanager_051.data.UnauthorizedException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TaskViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = Repository(
        settings = DataStoreSettings(application)
    )
    private val _uiState = MutableStateFlow(UIState())
    val uiState: StateFlow<UIState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.task,
                repository.categories,
                repository.onlyNotCompleted,
                repository.totalNotComplete,
                repository.authSession
            ) { list, categories, onlyNotCompleted, total, session ->
                Data(list, categories, onlyNotCompleted, total, session)
            }.collect { data ->
                _uiState.update { state ->
                    state.copy(
                        list = data.list,
                        categories = data.categories,
                        onlyNotCompleted = data.onlyNotCompleted,
                        totalNotCompleted = data.total,
                        authSession = data.session
                    )
                }
            }
        }
        viewModelScope.launch {
            runCatching { repository.restoreSession() }
                .onFailure { e ->
                    if (e is UnauthorizedException) {
                        _uiState.update {
                            it.copy(
                                adminOverview = null,
                                editedTask = null,
                                message = "Sesi berakhir, silakan login ulang"
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(message = "Gagal memuat data: ${e.message}")
                        }
                    }
                }
            _uiState.update { it.copy(authChecking = false) }
        }
    }

    private fun handleFailure(prefix: String, error: Throwable) {
        if (error is UnauthorizedException) {
            _uiState.update {
                it.copy(
                    adminOverview = null,
                    editedTask = null,
                    loading = false,
                    message = "Sesi berakhir, silakan login ulang"
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    loading = false,
                    message = "$prefix: ${error.message}"
                )
            }
        }
    }

    fun onEvent(event: Event) {
        when (event) {
            is Event.EmailChanged -> {
                _uiState.update { it.copy(inputEmail = event.value) }
            }
            is Event.PasswordChanged -> {
                _uiState.update { it.copy(inputPassword = event.value) }
            }
            is Event.DisplayNameChanged -> {
                _uiState.update { it.copy(inputDisplayName = event.value) }
            }
            is Event.SwitchAuthMode -> {
                _uiState.update { state ->
                    val nextMode = if (state.authMode == AuthMode.LOGIN) AuthMode.REGISTER else AuthMode.LOGIN
                    state.copy(authMode = nextMode, message = null)
                }
            }
            is Event.SubmitAuth -> {
                val state = _uiState.value
                val email = state.inputEmail.trim()
                val password = state.inputPassword
                val displayName = state.inputDisplayName.trim()

                if (email.isBlank() || !email.contains("@")) {
                    _uiState.update { it.copy(message = "Email wajib diisi dengan benar") }
                    return
                }
                if (state.authMode == AuthMode.REGISTER) {
                    if (displayName.isBlank()) {
                        _uiState.update { it.copy(message = "Nama tampilan tidak boleh kosong") }
                        return
                    }
                    if (password.length < 6) {
                        _uiState.update { it.copy(message = "Password minimal 6 karakter") }
                        return
                    }
                } else if (password.isBlank()) {
                    _uiState.update { it.copy(message = "Password tidak boleh kosong") }
                    return
                }

                viewModelScope.launch {
                    _uiState.update { it.copy(authLoading = true, message = null) }
                    runCatching {
                        val session = if (state.authMode == AuthMode.REGISTER) {
                            repository.register(email, password, displayName)
                        } else {
                            repository.login(email, password)
                        }
                        repository.refresh()
                        session
                    }.onSuccess { session ->
                        val label = if (state.authMode == AuthMode.REGISTER) {
                            "Akun dibuat. Halo, ${session.user.displayName}"
                        } else {
                            "Berhasil login sebagai ${session.user.displayName}"
                        }
                        _uiState.update {
                            it.copy(
                                authLoading = false,
                                inputPassword = "",
                                inputDisplayName = "",
                                adminOverview = null,
                                message = label
                            )
                        }
                    }.onFailure { e ->
                        _uiState.update {
                            it.copy(
                                authLoading = false,
                                message = e.message ?: "Gagal autentikasi"
                            )
                        }
                    }
                }
            }
            is Event.Logout -> {
                viewModelScope.launch {
                    repository.logout()
                    _uiState.update {
                        it.copy(
                            inputPassword = "",
                            adminOverview = null,
                            editedTask = null,
                            selectedCategoryId = null,
                            inputTaskName = "",
                            inputContent = "",
                            inputCategoryName = "",
                            message = "Berhasil logout"
                        )
                    }
                }
            }
            is Event.LoadAdminOverview -> {
                viewModelScope.launch {
                    runCatching { repository.getAdminOverview() }
                        .onSuccess { overview ->
                            _uiState.update {
                                it.copy(
                                    adminOverview = overview,
                                    message = "Statistik admin diperbarui"
                                )
                            }
                        }
                        .onFailure { e -> handleFailure("Gagal memuat statistik admin", e) }
                }
            }
            is Event.Refresh -> {
                viewModelScope.launch {
                    _uiState.update { it.copy(loading = true) }
                    runCatching { repository.refresh() }
                        .onSuccess {
                            _uiState.update { it.copy(loading = false, message = "Data diperbarui") }
                        }
                        .onFailure { e -> handleFailure("Gagal memuat data", e) }
                }
            }
            is Event.TitleChanged -> {
                _uiState.update { it.copy(inputTaskName = event.value) }
            }
            is Event.ContentChanged -> {
                _uiState.update { it.copy(inputContent = event.value) }
            }
            is Event.CategoryNameChanged -> {
                _uiState.update { it.copy(inputCategoryName = event.value) }
            }
            is Event.CategorySelected -> {
                _uiState.update { it.copy(selectedCategoryId = event.categoryId) }
            }
            is Event.AddCategory -> {
                val categoryName = _uiState.value.inputCategoryName.trim()
                if (categoryName.isBlank()) {
                    _uiState.update { it.copy(message = "Nama kategori tidak boleh kosong") }
                    return
                }
                viewModelScope.launch {
                    runCatching { repository.addCategory(categoryName) }
                        .onSuccess {
                            _uiState.update {
                                it.copy(
                                    inputCategoryName = "",
                                    message = "Kategori ditambahkan"
                                )
                            }
                        }
                        .onFailure { e -> handleFailure("Gagal menambah kategori", e) }
                }
            }
            is Event.DeleteCategory -> {
                viewModelScope.launch {
                    runCatching { repository.deleteCategory(event.category) }
                        .onSuccess {
                            _uiState.update { state ->
                                state.copy(
                                    selectedCategoryId = if (state.selectedCategoryId == event.category.id) null else state.selectedCategoryId,
                                    message = "Kategori dihapus"
                                )
                            }
                        }
                        .onFailure { e -> handleFailure("Gagal menghapus kategori", e) }
                }
            }
            is Event.AddSubtask -> {
                if (event.title.isBlank()) {
                    _uiState.update { it.copy(message = "Subtugas tidak boleh kosong") }
                    return
                }
                viewModelScope.launch {
                    runCatching { repository.addSubtask(event.taskId, event.title) }
                        .onFailure { e -> handleFailure("Gagal menambah subtugas", e) }
                }
            }
            is Event.ToggleSubtask -> {
                viewModelScope.launch {
                    runCatching { repository.toggleSubtask(event.subtask) }
                        .onFailure { e -> handleFailure("Gagal memperbarui subtugas", e) }
                }
            }
            is Event.DeleteSubtask -> {
                viewModelScope.launch {
                    runCatching { repository.deleteSubtask(event.subtask) }
                        .onFailure { e -> handleFailure("Gagal menghapus subtugas", e) }
                }
            }
            is Event.Save -> {
                val currentState = _uiState.value
                if (currentState.inputTaskName.isBlank()) {
                    _uiState.update { it.copy(message = "Judul tugas tidak boleh kosong") }
                    return
                }
                viewModelScope.launch {
                    val edited = currentState.editedTask
                    if (edited != null) {
                        runCatching {
                            repository.change(
                                edited.copy(
                                    name = currentState.inputTaskName,
                                    description = currentState.inputContent,
                                    categoryId = currentState.selectedCategoryId
                                )
                            )
                        }.onSuccess {
                            _uiState.update {
                                it.copy(
                                    editedTask = null,
                                    inputTaskName = "",
                                    inputContent = "",
                                    selectedCategoryId = null,
                                    message = "Tugas diperbarui"
                                )
                            }
                        }.onFailure { e -> handleFailure("Gagal memperbarui tugas", e) }
                    } else {
                        runCatching {
                            repository.add(
                                name = currentState.inputTaskName,
                                description = currentState.inputContent,
                                categoryId = currentState.selectedCategoryId
                            )
                        }.onSuccess {
                            _uiState.update {
                                it.copy(
                                    inputTaskName = "",
                                    inputContent = "",
                                    selectedCategoryId = null,
                                    message = "Tugas ditambahkan"
                                )
                            }
                        }.onFailure { e -> handleFailure("Gagal menambah tugas", e) }
                    }
                }
            }
            is Event.Delete -> {
                viewModelScope.launch {
                    runCatching { repository.delete(event.id) }
                        .onSuccess {
                            _uiState.update { it.copy(message = "Tugas dihapus") }
                        }
                        .onFailure { e -> handleFailure("Gagal menghapus tugas", e) }
                }
            }
            is Event.Completed -> {
                viewModelScope.launch {
                    runCatching { repository.changeToCompleted(event.task) }
                        .onFailure { e -> handleFailure("Gagal memperbarui tugas", e) }
                }
            }
            is Event.StartEdit -> {
                _uiState.update {
                    it.copy(
                        editedTask = event.task,
                        inputTaskName = event.task.name,
                        inputContent = event.task.description,
                        selectedCategoryId = event.task.categoryId
                    )
                }
            }
            is Event.CancelEdit -> {
                _uiState.update {
                    it.copy(
                        editedTask = null,
                        inputTaskName = "",
                        inputContent = "",
                        selectedCategoryId = null
                    )
                }
            }
            is Event.ShowContentChange -> {
                viewModelScope.launch {
                    repository.saveOnlyNotCompleted(event.value)
                }
            }
        }
    }

    private data class Data(
        val list: List<TaskWithDetails>,
        val categories: List<Category>,
        val onlyNotCompleted: Boolean,
        val total: Int,
        val session: AuthSession?
    )
}
