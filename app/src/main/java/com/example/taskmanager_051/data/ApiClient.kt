package com.example.taskmanager_051.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ApiClient(private val baseUrl: String = ApiConfig.BASE_URL) {

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        token: String? = null
    ): String = withContext(Dispatchers.IO) {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = parseErrorMessage(code, text)
                if (code == 401) {
                    throw UnauthorizedException(message)
                }
                throw ApiException(code, message)
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun parseErrorMessage(code: Int, rawBody: String): String {
        if (rawBody.isBlank()) return "HTTP $code"
        return runCatching {
            val json = JSONObject(rawBody)
            json.optString("error").ifBlank { "HTTP $code: $rawBody" }
        }.getOrElse { "HTTP $code: $rawBody" }
    }

    private fun parseAuthUser(obj: JSONObject): AuthUser {
        return AuthUser(
            id = obj.getString("id"),
            email = obj.optString("email", ""),
            displayName = obj.optString("displayName", ""),
            role = obj.optString("role", "user")
        )
    }

    private fun parseAuthSession(raw: String): AuthSession {
        val obj = JSONObject(raw)
        return AuthSession(
            accessToken = obj.getString("accessToken"),
            refreshToken = obj.getString("refreshToken"),
            user = parseAuthUser(obj.getJSONObject("user"))
        )
    }

    suspend fun register(email: String, password: String, displayName: String): AuthSession {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .put("displayName", displayName.trim())
        return parseAuthSession(request("POST", "/auth/register", body))
    }

    suspend fun login(email: String, password: String): AuthSession {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
        return parseAuthSession(request("POST", "/auth/login", body))
    }

    suspend fun refresh(refreshToken: String): AuthSession {
        val body = JSONObject().put("refreshToken", refreshToken)
        return parseAuthSession(request("POST", "/auth/refresh", body))
    }

    suspend fun me(token: String): AuthUser {
        val obj = JSONObject(request("GET", "/auth/me", token = token))
        return parseAuthUser(obj)
    }

    suspend fun logout(token: String) {
        request("POST", "/auth/logout", token = token)
    }

    suspend fun getAdminOverview(token: String): AdminOverview {
        val obj = JSONObject(request("GET", "/admin/overview", token = token))
        return AdminOverview(
            totalUsers = obj.optInt("totalUsers", 0),
            totalCategories = obj.optInt("totalCategories", 0),
            totalTasks = obj.optInt("totalTasks", 0),
            totalCompletedTasks = obj.optInt("totalCompletedTasks", 0)
        )
    }

    suspend fun getCategories(token: String): List<Category> {
        val arr = JSONArray(request("GET", "/categories", token = token))
        return List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            Category(id = obj.getLong("id"), name = obj.getString("name"))
        }
    }

    suspend fun addCategory(token: String, name: String) {
        request("POST", "/categories", JSONObject().put("name", name.trim()), token = token)
    }

    suspend fun deleteCategory(token: String, id: Long) {
        request("DELETE", "/categories/$id", token = token)
    }

    suspend fun getTasks(token: String): List<TaskWithDetails> {
        val arr = JSONArray(request("GET", "/tasks", token = token))
        return List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            val categoryId = if (obj.isNull("categoryId")) null else obj.getLong("categoryId")
            val category = if (obj.isNull("category")) {
                null
            } else {
                val c = obj.getJSONObject("category")
                Category(id = c.getLong("id"), name = c.getString("name"))
            }
            val subArr = obj.optJSONArray("subtask") ?: JSONArray()
            val subtasks = List(subArr.length()) { j ->
                val s = subArr.getJSONObject(j)
                Subtask(
                    id = s.getLong("id"),
                    taskId = s.getLong("taskId"),
                    title = s.getString("title"),
                    completed = s.getBoolean("completed")
                )
            }
            TaskWithDetails(
                task = Task(
                    id = obj.getLong("id"),
                    categoryId = categoryId,
                    name = obj.getString("name"),
                    description = obj.optString("description", ""),
                    completed = obj.getBoolean("completed"),
                    createdAt = obj.getLong("createdAt")
                ),
                category = category,
                subtask = subtasks
            )
        }
    }

    suspend fun addTask(token: String, name: String, description: String, categoryId: Long?) {
        val body = JSONObject()
            .put("name", name.trim())
            .put("description", description.trim())
            .put("categoryId", categoryId ?: JSONObject.NULL)
        request("POST", "/tasks", body, token = token)
    }

    suspend fun updateTask(token: String, task: Task) {
        val body = JSONObject()
            .put("name", task.name.trim())
            .put("description", task.description.trim())
            .put("completed", task.completed)
            .put("categoryId", task.categoryId ?: JSONObject.NULL)
        request("PUT", "/tasks/${task.id}", body, token = token)
    }

    suspend fun deleteTask(token: String, id: Long) {
        request("DELETE", "/tasks/$id", token = token)
    }

    suspend fun addSubtask(token: String, taskId: Long, title: String) {
        request(
            "POST",
            "/tasks/$taskId/subtasks",
            JSONObject().put("title", title.trim()),
            token = token
        )
    }

    suspend fun updateSubtask(token: String, subtask: Subtask) {
        val body = JSONObject()
            .put("title", subtask.title.trim())
            .put("completed", subtask.completed)
        request("PUT", "/subtasks/${subtask.id}", body, token = token)
    }

    suspend fun deleteSubtask(token: String, id: Long) {
        request("DELETE", "/subtasks/$id", token = token)
    }
}
