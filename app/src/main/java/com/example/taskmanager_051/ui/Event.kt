package com.example.taskmanager_051.ui

import com.example.taskmanager_051.data.Category
import com.example.taskmanager_051.data.Subtask
import com.example.taskmanager_051.data.Task

sealed interface Event {
    data class EmailChanged(val value: String) : Event
    data class PasswordChanged(val value: String) : Event
    data class DisplayNameChanged(val value: String) : Event
    data object SwitchAuthMode : Event
    data object SubmitAuth : Event
    data object Logout : Event
    data object LoadAdminOverview : Event
    data object Refresh : Event
    data class TitleChanged(val value: String) : Event
    data class ContentChanged(val value: String) : Event
    data class CategoryNameChanged(val value: String) : Event
    data class CategorySelected(val categoryId: Long?) : Event
    data object AddCategory : Event
    data class DeleteCategory(val category: Category) : Event
    data class AddSubtask(val taskId: Long, val title: String) : Event
    data class ToggleSubtask(val subtask: Subtask) : Event
    data class DeleteSubtask(val subtask: Subtask) : Event
    data object Save : Event
    data class Delete(val id: Long) : Event
    data class Completed(val task: Task) : Event
    data class StartEdit(val task: Task) : Event
    data object CancelEdit : Event
    data class ShowContentChange(val value: Boolean) : Event
}
