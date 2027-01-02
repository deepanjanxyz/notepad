package com.deepanjanxyz.notepad.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.desktop.data.AppLockConfig
import com.deepanjanxyz.notepad.domain.security.SharedEncryptedBackup

/**
 * Full-window lock overlay protecting Elite Memo Pro Desktop until the user
 * enters the password matching the saved salted PBKDF2 proof.
 */
@Composable
fun AppLockScreen(
    lockConfig: AppLockConfig,
    onUnlocked: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier.width(380.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "Elite Memo Pro Locked",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "Enter your app password to unlock your notes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorText = ""
                    },
                    label = { Text("App password") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = errorText.isNotBlank(),
                    supportingText = if (errorText.isNotBlank()) ({ Text(errorText) }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (lockConfig.matches(password)) {
                            onUnlocked()
                        } else {
                            errorText = "Incorrect password. Try again."
                        }
                    },
                    enabled = password.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock")
                }
            }
        }
    }
}

@Composable
fun AppLockSettingsDialog(
    current: AppLockConfig,
    onSave: (AppLockConfig) -> Unit,
    onLockNow: () -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(current.enabled) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("App Lock Password", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Protect this desktop app with a password. Only a salted PBKDF2 proof is stored locally — never the plaintext password.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Require password on launch", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        errorMsg = ""
                    },
                    label = {
                        Text(
                            if (current.isConfigured) "New password (leave blank to keep)"
                            else "Set password (min ${SharedEncryptedBackup.MIN_PASSWORD_LENGTH} chars)"
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (newPassword.isNotEmpty()) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            errorMsg = ""
                        },
                        label = { Text("Confirm password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (errorMsg.isNotBlank()) {
                    Text(
                        text = errorMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (current.enabled && current.isConfigured) {
                    OutlinedButton(onClick = onLockNow) { Text("Lock Now") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newPassword.isNotEmpty()) {
                        if (newPassword.length < SharedEncryptedBackup.MIN_PASSWORD_LENGTH) {
                            errorMsg = "Password must be at least ${SharedEncryptedBackup.MIN_PASSWORD_LENGTH} characters."
                            return@Button
                        }
                        if (newPassword != confirmPassword) {
                            errorMsg = "Passwords do not match."
                            return@Button
                        }
                        val (salt, proof) = SharedEncryptedBackup.createPasswordProof(newPassword)
                        onSave(AppLockConfig(enabled = enabled, saltHex = salt, proofHex = proof))
                    } else if (enabled && !current.isConfigured) {
                        errorMsg = "Set a password before enabling App Lock."
                        return@Button
                    } else {
                        onSave(current.copy(enabled = enabled))
                    }
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        }
    )
}
