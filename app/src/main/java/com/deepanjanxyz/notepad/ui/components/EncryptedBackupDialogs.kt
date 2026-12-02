package com.deepanjanxyz.notepad.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.R
import com.deepanjanxyz.notepad.backup.EncryptedBackup

/**
 * The password prompt for creating an encrypted backup.
 *
 * Two fields are used because a mistyped password cannot be recovered: the file
 * would simply never open again. The guidance recommends eight characters while
 * allowing four, so a short, easy password is the user's choice rather than a
 * validation error.
 *
 * `LongMethod` is suppressed because the state, validation and dialog layout are
 * one flow; splitting them would thread the same fields through another layer.
 */
@Suppress("LongMethod")
@Composable
fun EncryptedBackupExportDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmationVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val passwordState = rememberTextFieldState()
    val confirmationState = rememberTextFieldState()

    val tooShort = stringResource(
        R.string.encrypted_backup_too_short,
        EncryptedBackup.MIN_PASSWORD_LENGTH
    )
    val mismatch = stringResource(R.string.encrypted_backup_mismatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.encrypted_backup_export_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                EncryptedBackupWarning()
                Spacer(Modifier.height(12.dp))
                PasswordField(
                    state = passwordState,
                    label = stringResource(R.string.encrypted_backup_password),
                    visible = passwordVisible,
                    onToggleVisibility = { passwordVisible = !passwordVisible },
                    imeAction = ImeAction.Next
                )
                Spacer(Modifier.height(8.dp))
                PasswordField(
                    state = confirmationState,
                    label = stringResource(R.string.encrypted_backup_confirm_password),
                    visible = confirmationVisible,
                    onToggleVisibility = { confirmationVisible = !confirmationVisible },
                    imeAction = ImeAction.Done
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val password = passwordState.text.toString()
                    val confirmation = confirmationState.text.toString()
                    error = when {
                        password.length < EncryptedBackup.MIN_PASSWORD_LENGTH -> tooShort
                        password != confirmation -> mismatch
                        else -> null
                    }
                    if (error == null) onConfirm(password)
                }
            ) {
                Text(stringResource(R.string.encrypted_backup_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.labels_cancel))
            }
        }
    )
}

/**
 * The password prompt for restoring an encrypted backup.
 *
 * The error text is owned by the caller because decryption happens off the UI
 * thread; the dialog stays open on a wrong password so the user can try again
 * without picking the file a second time.
 *
 * `LongMethod` is suppressed for the same reason as the export dialog: its
 * fields, progress state and layout are one dialog, not separate concerns.
 */
@Suppress("LongMethod")
@Composable
fun EncryptedBackupRestoreDialog(
    fileName: String,
    error: String?,
    working: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passwordVisible by remember { mutableStateOf(false) }
    val passwordState = rememberTextFieldState()

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(stringResource(R.string.encrypted_backup_restore_dialog_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.encrypted_backup_restore_dialog_desc, fileName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                PasswordField(
                    state = passwordState,
                    label = stringResource(R.string.encrypted_backup_password),
                    visible = passwordVisible,
                    onToggleVisibility = { passwordVisible = !passwordVisible },
                    imeAction = ImeAction.Done
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (working) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.encrypted_backup_decrypting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working,
                onClick = { onConfirm(passwordState.text.toString()) }
            ) {
                Text(stringResource(R.string.encrypted_backup_restore_action))
            }
        },
        dismissButton = {
            TextButton(enabled = !working, onClick = onDismiss) {
                Text(stringResource(R.string.labels_cancel))
            }
        }
    )
}

@Composable
private fun EncryptedBackupWarning() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.encrypted_backup_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun PasswordField(
    state: TextFieldState,
    label: String,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    imeAction: ImeAction
) {
    OutlinedSecureTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        textObfuscationMode = if (visible) {
            TextObfuscationMode.Visible
        } else {
            TextObfuscationMode.Hidden
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction
        ),
        trailingIcon = {
            IconButton(onClick = onToggleVisibility) {
                Icon(
                    imageVector = if (visible) {
                        Icons.Default.VisibilityOff
                    } else {
                        Icons.Default.Visibility
                    },
                    contentDescription = stringResource(
                        if (visible) {
                            R.string.encrypted_backup_hide_password
                        } else {
                            R.string.encrypted_backup_show_password
                        }
                    )
                )
            }
        }
    )
}
