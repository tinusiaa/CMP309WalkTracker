package com.cmp309.walktracker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest

//ViewModel responsible for securely managing user authentication via Firebase.
class AuthViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()

    var isLoading by mutableStateOf(false)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    var isAuthSuccessful by mutableStateOf(false)
        private set

    //Attempts to authenticate an existing user with Firebase.
    fun login(email: String, pass: String) {
        // 1. Basic Input Validation
        if (email.isBlank() || pass.isBlank()) {
            errorMessage = "Please fill out all fields."
            return
        }

        isLoading = true
        errorMessage = null

        auth.signInWithEmailAndPassword(email.trim(), pass)
            .addOnCompleteListener { task ->
                isLoading = false
                if (task.isSuccessful) {
                    isAuthSuccessful = true
                } else {
                    // Extract the error from Firebase and display it to the user
                    errorMessage = task.exception?.localizedMessage ?: "Login failed"
                }
            }
    }

    // Creates a new user account
    fun register(email: String, pass: String, name: String) {
        if (email.isBlank() || pass.isBlank()) {
            errorMessage = "Please fill out all required fields."
            return
        }

        if (pass.length < 6) {
            errorMessage = "Password must be at least 6 characters."
            return
        }

        isLoading = true
        errorMessage = null

        auth.createUserWithEmailAndPassword(email.trim(), pass)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val user = auth.currentUser

                    if (name.isNotBlank() && user != null) {
                        val profileUpdates = UserProfileChangeRequest.Builder()
                            .setDisplayName(name.trim())
                            .build()

                        user.updateProfile(profileUpdates).addOnCompleteListener {
                            isLoading = false
                            isAuthSuccessful = true
                        }
                    } else {
                        isLoading = false
                        isAuthSuccessful = true
                    }
                } else {
                    isLoading = false
                    // Catch errors like "Email already in use" or "Badly formatted email"
                    errorMessage = task.exception?.localizedMessage ?: "Registration failed"
                }
            }
    }

    // Clears the active Firebase session
    fun logout() {
        auth.signOut()
        isAuthSuccessful = false
    }
}