package com.cmp309.walktracker

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

//Screen that displaying the user's profile and application settings
@Composable
fun AccountScreen(
    currentTheme: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onLogout: () -> Unit
) {
    // Extract the current user's details from the Firebase
    // If the user registered without a name, we fall back to a localized default string
    val user = FirebaseAuth.getInstance().currentUser
    val userName = user?.displayName.takeIf { !it.isNullOrBlank() } ?: stringResource(R.string.default_username)
    val userEmail = user?.email ?: stringResource(R.string.unknown_email)

    // A scroll state allows the column to gracefully scroll if the user's screen is too short
    // or if the device is rotated into landscape mode
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = stringResource(R.string.cd_profile),
            modifier = Modifier.size(100.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.hello_user, userName),
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(text = userEmail, fontSize = 16.sp, color = Color.Gray)

        Spacer(modifier = Modifier.height(48.dp))

        Text(
            text = stringResource(R.string.app_theme),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(12.dp))

        // A horizontal row to evenly distribute the theme selection buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ThemeButton(stringResource(R.string.theme_system), ThemeMode.SYSTEM, currentTheme, onThemeChange)
            ThemeButton(stringResource(R.string.theme_light), ThemeMode.LIGHT, currentTheme, onThemeChange)
            ThemeButton(stringResource(R.string.theme_dark), ThemeMode.DARK, currentTheme, onThemeChange)
        }

        Spacer(modifier = Modifier.height(48.dp))

        Button(
            onClick = {
                // Clear the active session token from the device and sign the user out
                FirebaseAuth.getInstance().signOut()
                onLogout()
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
        ) {
            Text(stringResource(R.string.action_logout), fontSize = 18.sp, color = Color.White)
        }
    }
}

//A reusable component for the theme selection buttons to stretch them to fill the row
@Composable
fun RowScope.ThemeButton(
    label: String,
    mode: ThemeMode,
    currentTheme: ThemeMode,
    onClick: (ThemeMode) -> Unit
) {
    val isSelected = mode == currentTheme

    // Visually distinguish the currently active theme
    if (isSelected) {
        Button(
            onClick = { onClick(mode) },
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
        ) {
            Text(label)
        }
    } else {
        OutlinedButton(
            onClick = { onClick(mode) },
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
        ) {
            Text(label)
        }
    }
}