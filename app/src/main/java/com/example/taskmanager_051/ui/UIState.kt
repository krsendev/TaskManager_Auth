package com.example.taskmanager_051.ui

import com.example.taskmanager_051.data.AdminOverview
import com.example.taskmanager_051.data.AuthSession
import com.example.taskmanager_051.data.Category
import com.example.taskmanager_051.data.Task
import com.example.taskmanager_051.data.TaskWithDetails

enum class AuthMode {
    LOGIN,
    REGISTER
}

data class UIState(
    val authSession: AuthSession? = null,
    val authChecking: Boolean = true,
    val authMode: AuthMode = AuthMode.LOGIN,
    val inputEmail: String = "",
    val inputPassword: String = "",
    val inputDisplayName: String = "",
    val authLoading: Boolean = false,
    val adminOverview: AdminOverview? = null,
    val list: List<TaskWithDetails> = emptyList(),
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: Long? = null,
    val inputCategoryName: String = "",
    val inputTaskName: String = "",
    val inputContent: String = "",
    val loading: Boolean = false,
    val message: String? = null,
    val editedTask: Task? = null,
    val onlyNotCompleted: Boolean = true,
    val totalNotCompleted: Int = 0
) {
    val Editing: Boolean get() = editedTask != null
    val isLoggedIn: Boolean get() = authSession != null
    val isAdmin: Boolean get() = authSession?.user?.isAdmin == true
}
