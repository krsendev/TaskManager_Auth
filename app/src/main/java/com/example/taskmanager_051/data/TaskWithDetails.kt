package com.example.taskmanager_051.data

data class TaskWithDetails(
    val task: Task,
    val category: Category? = null,
    val subtask: List<Subtask> = emptyList()
)
