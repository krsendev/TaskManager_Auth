package com.example.taskmanager_051.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.taskmanager_051.data.AdminOverview
import com.example.taskmanager_051.data.AuthSession
import com.example.taskmanager_051.data.AuthUser
import com.example.taskmanager_051.data.Category
import com.example.taskmanager_051.data.Subtask
import com.example.taskmanager_051.data.Task
import com.example.taskmanager_051.data.TaskWithDetails
import com.example.taskmanager_051.ui.theme.TaskManagerAuthTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Screen(viewModel: TaskViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Content(state = state, onEvent = viewModel::onEvent)
}

private fun isErrorMessage(message: String): Boolean {
    return listOf("kosong", "gagal", "salah", "berakhir", "ditolak", "wajib", "minimal")
        .any { message.contains(it, ignoreCase = true) }
}

@Composable
fun Content(
    state: UIState,
    onEvent: (Event) -> Unit,
) {
    when {
        state.authChecking -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Memeriksa sesi...")
                }
            }
        }
        !state.isLoggedIn -> {
            AuthScreen(state = state, onEvent = onEvent)
        }
        else -> {
            MainScreen(state = state, onEvent = onEvent)
        }
    }
}

@Composable
private fun AuthScreen(
    state: UIState,
    onEvent: (Event) -> Unit
) {
    val isRegister = state.authMode == AuthMode.REGISTER
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "TaskManager Auth",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    if (isRegister) "Daftar akun baru" else "Masuk ke akun kamu",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isRegister) {
                    OutlinedTextField(
                        value = state.inputDisplayName,
                        onValueChange = { onEvent(Event.DisplayNameChanged(it)) },
                        label = { Text("Nama Tampilan") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !state.authLoading
                    )
                }
                OutlinedTextField(
                    value = state.inputEmail,
                    onValueChange = { onEvent(Event.EmailChanged(it)) },
                    label = { Text("Email") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !state.authLoading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                OutlinedTextField(
                    value = state.inputPassword,
                    onValueChange = { onEvent(Event.PasswordChanged(it)) },
                    label = { Text("Password") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !state.authLoading,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                state.message?.let { pesan ->
                    Text(
                        text = pesan,
                        color = if (isErrorMessage(pesan)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                Button(
                    onClick = { onEvent(Event.SubmitAuth) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.authLoading
                ) {
                    if (state.authLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 8.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    Text(if (isRegister) "Daftar" else "Masuk")
                }
                TextButton(
                    onClick = { onEvent(Event.SwitchAuthMode) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.authLoading
                ) {
                    Text(if (isRegister) "Sudah punya akun? Masuk" else "Belum punya akun? Daftar")
                }
            }
        }
    }
}

@Composable
private fun MainScreen(
    state: UIState,
    onEvent: (Event) -> Unit
) {
    val user = state.authSession?.user
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val greets = user?.displayName?.ifBlank { "User" } ?: "User"
        Text("TaskManager", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Halo, $greets!",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (user != null) {
            AccountCard(user = user, state = state, onEvent = onEvent)
        }
        if (state.isAdmin) {
            AdminCard(overview = state.adminOverview, onEvent = onEvent)
        }
        CategoryCard(state = state, onEvent = onEvent)
        TaskForm(state = state, onEvent = onEvent)

        state.message?.let { pesan ->
            Text(
                text = pesan,
                color = if (isErrorMessage(pesan)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }

        HorizontalDivider()
        Text(
            if (state.loading) "Loading..." else "${state.totalNotCompleted} tugas belum selesai",
            style = MaterialTheme.typography.titleMedium
        )
        TaskList(state = state, onEvent = onEvent)
    }
}

@Composable
private fun AccountCard(
    user: AuthUser,
    state: UIState,
    onEvent: (Event) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(user.displayName.ifBlank { "User" }, fontWeight = FontWeight.SemiBold)
            Text(
                user.email,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Role: ${user.role}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Belum Selesai", modifier = Modifier.weight(1f))
                Switch(
                    checked = state.onlyNotCompleted,
                    onCheckedChange = { onEvent(Event.ShowContentChange(it)) }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onEvent(Event.Refresh) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Refresh")
                }
                Button(
                    onClick = { onEvent(Event.Logout) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Logout")
                }
            }
        }
    }
}

@Composable
private fun AdminCard(
    overview: AdminOverview?,
    onEvent: (Event) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Panel Admin", fontWeight = FontWeight.SemiBold)
            if (overview != null) {
                Text("Total user: ${overview.totalUsers}", style = MaterialTheme.typography.bodySmall)
                Text("Total kategori: ${overview.totalCategories}", style = MaterialTheme.typography.bodySmall)
                Text("Total tugas: ${overview.totalTasks}", style = MaterialTheme.typography.bodySmall)
                Text("Tugas selesai: ${overview.totalCompletedTasks}", style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    "Statistik belum dimuat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { onEvent(Event.LoadAdminOverview) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Muat Statistik")
            }
        }
    }
}

@Composable
private fun CategoryCard(
    state: UIState,
    onEvent: (Event) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Kategori", fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.inputCategoryName,
                    onValueChange = { onEvent(Event.CategoryNameChanged(it)) },
                    label = { Text("Nama Kategori") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(onClick = { onEvent(Event.AddCategory) }) {
                    Text("Tambah")
                }
            }
            if (state.categories.isEmpty()) {
                Text(
                    "Belum ada kategori.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.categories.forEach { category ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = state.selectedCategoryId == category.id,
                                onClick = {
                                    val next = if (state.selectedCategoryId == category.id) null else category.id
                                    onEvent(Event.CategorySelected(next))
                                },
                                label = { Text(category.name) }
                            )
                            TextButton(onClick = { onEvent(Event.DeleteCategory(category)) }) {
                                Text("x")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskForm(
    state: UIState,
    onEvent: (Event) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (state.Editing) "Mengedit tugas" else "Tugas baru",
            style = MaterialTheme.typography.titleMedium
        )
        OutlinedTextField(
            value = state.inputTaskName,
            onValueChange = { onEvent(Event.TitleChanged(it)) },
            label = { Text("Judul Tugas") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = state.inputContent,
            onValueChange = { onEvent(Event.ContentChanged(it)) },
            label = { Text("Deskripsi") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        if (state.categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedCategoryId == null,
                    onClick = { onEvent(Event.CategorySelected(null)) },
                    label = { Text("Tanpa Kategori") }
                )
                state.categories.forEach { category ->
                    FilterChip(
                        selected = state.selectedCategoryId == category.id,
                        onClick = { onEvent(Event.CategorySelected(category.id)) },
                        label = { Text(category.name) }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onEvent(Event.Save) },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (state.Editing) "Perbarui" else "Simpan")
            }
            if (state.Editing) {
                TextButton(onClick = { onEvent(Event.CancelEdit) }) {
                    Text("Batal")
                }
            }
        }
    }
}

@Composable
private fun TaskList(
    state: UIState,
    onEvent: (Event) -> Unit
) {
    when {
        state.loading -> CircularProgressIndicator()
        state.list.isEmpty() -> Text(
            if (state.onlyNotCompleted) "Semua tugas sudah selesai."
            else "Belum ada tugas yang dibuat."
        )
        else -> state.list.forEach { item ->
            TaskCard(
                item = item,
                onEvent = onEvent
            )
        }
    }
}

@Composable
private fun TaskCard(
    item: TaskWithDetails,
    onEvent: (Event) -> Unit
) {
    val task = item.task
    var subtaskInput by remember(task.id) { mutableStateOf("") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = task.completed,
                    onCheckedChange = { onEvent(Event.Completed(task)) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        task.name,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else null
                    )
                    item.category?.let {
                        Text(
                            "Kategori: ${it.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        task.description.ifBlank { "-" },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        timeFormat(task.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row {
                        TextButton(onClick = { onEvent(Event.StartEdit(task)) }) {
                            Text("Edit")
                        }
                        TextButton(onClick = { onEvent(Event.Delete(task.id)) }) {
                            Text("Hapus")
                        }
                    }
                }
            }
            if (item.subtask.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    "Subtugas",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                item.subtask.forEach { sub ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = sub.completed,
                            onCheckedChange = { onEvent(Event.ToggleSubtask(sub)) }
                        )
                        Text(
                            sub.title,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            textDecoration = if (sub.completed) TextDecoration.LineThrough else null
                        )
                        TextButton(onClick = { onEvent(Event.DeleteSubtask(sub)) }) {
                            Text("Hapus")
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = subtaskInput,
                    onValueChange = { subtaskInput = it },
                    label = { Text("Subtugas baru") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(
                    onClick = {
                        val trimmed = subtaskInput.trim()
                        onEvent(Event.AddSubtask(task.id, trimmed))
                        if (trimmed.isNotBlank()) {
                            subtaskInput = ""
                        }
                    }
                ) {
                    Text("+")
                }
            }
        }
    }
}

private fun timeFormat(epochMillis: Long): String {
    val formatter = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))
    return formatter.format(Date(epochMillis))
}

@Preview(showBackground = true, name = "Login")
@Composable
private fun AuthScreenPreview() {
    TaskManagerAuthTheme {
        Content(
            state = UIState(
                authChecking = false,
                inputEmail = "krisna@example.com"
            ),
            onEvent = {}
        )
    }
}

@Preview(showBackground = true, name = "Ada tugas")
@Composable
private fun TaskContentPreview() {
    TaskManagerAuthTheme {
        Content(
            state = UIState(
                authChecking = false,
                authSession = AuthSession(
                    accessToken = "token",
                    refreshToken = "refresh",
                    user = AuthUser(
                        id = "uuid-1",
                        email = "krisna@example.com",
                        displayName = "Krisna",
                        role = "admin"
                    )
                ),
                adminOverview = AdminOverview(2, 3, 5, 2),
                totalNotCompleted = 1,
                categories = listOf(Category(1, "Kuliah"), Category(2, "Pribadi")),
                list = listOf(
                    TaskWithDetails(
                        task = Task(
                            1,
                            1,
                            "Membuat Jurnal SINTA 5",
                            "Tugas Mata Kuliah METOPEN",
                            false,
                            1_764_000_000_000
                        ),
                        category = Category(1, "Kuliah"),
                        subtask = listOf(
                            Subtask(1, 1, "Cari referensi", false)
                        )
                    )
                )
            ),
            onEvent = {}
        )
    }
}
