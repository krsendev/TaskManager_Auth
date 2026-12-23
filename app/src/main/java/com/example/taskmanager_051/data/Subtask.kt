package com.example.taskmanager_051.data

data class Subtask(
    val id: Long = 0,
    val taskId: Long,
    val title: String,
    val completed: Boolean = false
)
