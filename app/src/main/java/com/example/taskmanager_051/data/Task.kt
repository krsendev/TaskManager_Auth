package com.example.taskmanager_051.data

data class Task(
    val id: Long = 0,
    val categoryId: Long? = null,
    val name: String,
    val description: String,
    val completed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
