package com.example.taskmanager_051

import com.example.taskmanager_051.data.AuthSession
import com.example.taskmanager_051.data.AuthUser
import com.example.taskmanager_051.ui.UIState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun authUser_isAdminMatchesRole() {
        assertTrue(AuthUser("1", "a@b.com", "Admin", "admin").isAdmin)
        assertTrue(AuthUser("2", "a@b.com", "Admin", "ADMIN").isAdmin)
        assertFalse(AuthUser("3", "u@b.com", "User", "user").isAdmin)
    }

    @Test
    fun uiState_authHelpersReflectSession() {
        val loggedOut = UIState(authChecking = false)
        assertFalse(loggedOut.isLoggedIn)
        assertFalse(loggedOut.isAdmin)

        val userState = UIState(
            authChecking = false,
            authSession = AuthSession("tok", "ref", AuthUser("1", "u@b.com", "User", "user"))
        )
        assertTrue(userState.isLoggedIn)
        assertFalse(userState.isAdmin)

        val adminState = UIState(
            authChecking = false,
            authSession = AuthSession("tok", "ref", AuthUser("2", "a@b.com", "Admin", "admin"))
        )
        assertTrue(adminState.isLoggedIn)
        assertTrue(adminState.isAdmin)
    }
}
