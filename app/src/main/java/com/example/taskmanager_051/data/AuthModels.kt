package com.example.taskmanager_051.data

data class AuthUser(
    val id: String,
    val email: String,
    val displayName: String,
    val role: String
) {
    val isAdmin: Boolean get() = role.equals("admin", ignoreCase = true)
}

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val user: AuthUser
)

data class AdminOverview(
    val totalUsers: Int,
    val totalCategories: Int,
    val totalTasks: Int,
    val totalCompletedTasks: Int
)

class ApiException(val code: Int, override val message: String) : Exception(message)

class UnauthorizedException(override val message: String) : Exception(message)
