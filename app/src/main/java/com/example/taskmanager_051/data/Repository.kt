package com.example.taskmanager_051.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class Repository(
    private val settings: DataStoreSettings,
    private val api: ApiClient = ApiClient()
) {
    private val tasksFlow = MutableStateFlow<List<TaskWithDetails>>(emptyList())
    private val categoriesFlow = MutableStateFlow<List<Category>>(emptyList())

    val authSession: Flow<AuthSession?> = settings.authSession
    val onlyNotCompleted: Flow<Boolean> = settings.onlyNotCompleted
    val categories: Flow<List<Category>> = categoriesFlow
    val totalNotComplete: Flow<Int> = tasksFlow.map { list ->
        list.count { !it.task.completed }
    }
    val task: Flow<List<TaskWithDetails>> = combine(
        tasksFlow,
        settings.onlyNotCompleted
    ) { tasks, onlyNotCompleted ->
        if (onlyNotCompleted) tasks.filter { !it.task.completed } else tasks
    }

    private suspend fun clearLocalAuth() {
        settings.clearSession()
        tasksFlow.value = emptyList()
        categoriesFlow.value = emptyList()
    }

    private suspend fun <T> withAuth(block: suspend (String) -> T): T {
        val session = settings.authSession.first()
            ?: throw UnauthorizedException("Silakan login terlebih dahulu")

        return try {
            block(session.accessToken)
        } catch (_: UnauthorizedException) {
            val refreshed = runCatching { api.refresh(session.refreshToken) }
                .getOrElse {
                    clearLocalAuth()
                    throw UnauthorizedException("Sesi berakhir, silakan login ulang")
                }
            settings.saveSession(refreshed)
            try {
                block(refreshed.accessToken)
            } catch (_: UnauthorizedException) {
                clearLocalAuth()
                throw UnauthorizedException("Sesi berakhir, silakan login ulang")
            }
        }
    }

    suspend fun register(email: String, password: String, displayName: String): AuthSession {
        val session = api.register(email, password, displayName)
        settings.saveSession(session)
        return session
    }

    suspend fun login(email: String, password: String): AuthSession {
        val session = api.login(email, password)
        settings.saveSession(session)
        return session
    }

    suspend fun restoreSession(): AuthUser? {
        val session = settings.authSession.first() ?: return null
        val user = withAuth { token -> api.me(token) }
        val latestSession = settings.authSession.first()
        if (latestSession != null && latestSession.user != user) {
            settings.saveSession(latestSession.copy(user = user))
        } else if (latestSession == null) {
            settings.saveSession(session.copy(user = user))
        }
        refresh()
        return user
    }

    suspend fun logout() {
        val session = settings.authSession.first()
        if (session != null) {
            runCatching { api.logout(session.accessToken) }
        }
        clearLocalAuth()
    }

    suspend fun getAdminOverview(): AdminOverview {
        return withAuth { token -> api.getAdminOverview(token) }
    }

    suspend fun refresh() {
        withAuth { token ->
            categoriesFlow.value = api.getCategories(token)
            tasksFlow.value = api.getTasks(token)
        }
    }

    suspend fun add(name: String, description: String, categoryId: Long? = null) {
        withAuth { token -> api.addTask(token, name, description, categoryId) }
        refresh()
    }

    suspend fun change(task: Task) {
        withAuth { token -> api.updateTask(token, task) }
        refresh()
    }

    suspend fun delete(id: Long) {
        withAuth { token -> api.deleteTask(token, id) }
        refresh()
    }

    suspend fun changeToCompleted(task: Task) {
        change(task.copy(completed = !task.completed))
    }

    suspend fun addCategory(name: String) {
        withAuth { token -> api.addCategory(token, name) }
        refresh()
    }

    suspend fun deleteCategory(category: Category) {
        withAuth { token -> api.deleteCategory(token, category.id) }
        refresh()
    }

    suspend fun addSubtask(taskId: Long, title: String) {
        withAuth { token -> api.addSubtask(token, taskId, title) }
        refresh()
    }

    suspend fun toggleSubtask(subtask: Subtask) {
        withAuth { token -> api.updateSubtask(token, subtask.copy(completed = !subtask.completed)) }
        refresh()
    }

    suspend fun deleteSubtask(subtask: Subtask) {
        withAuth { token -> api.deleteSubtask(token, subtask.id) }
        refresh()
    }

    suspend fun saveOnlyNotCompleted(value: Boolean) {
        settings.saveOnlyNotCompleted(value)
    }
}
