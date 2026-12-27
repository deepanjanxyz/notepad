package com.deepanjanxyz.notepad.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.R

@Composable
internal fun ConnectionSecurityStatus(
    httpsActive: Boolean,
    modifier: Modifier = Modifier,
    certValid: Boolean? = null,
    fingerprint: String? = null,
    expiresAt: String? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(
                    if (httpsActive) R.string.elite_memo_api_https_active
                    else R.string.elite_memo_api_https_inactive
                ),
                style = MaterialTheme.typography.labelLarge,
                color = if (httpsActive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
            if (certValid != null) {
                Text(
                    text = if (certValid) {
                        "Local Root CA is valid" + expiresAt?.takeIf { it.isNotBlank() }?.let { " (until $it)" }.orEmpty()
                    } else {
                        "Local Root CA is expired or invalid — restart the server to regenerate it."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (certValid) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.error
                )
            } else {
                Text(
                    text = stringResource(R.string.elite_memo_api_certificate_not_verified),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            fingerprint?.takeIf { it.isNotBlank() }?.let { safeFingerprint ->
                Text(
                    text = "SHA-256: $safeFingerprint",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = stringResource(R.string.elite_memo_api_certificate_install_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
