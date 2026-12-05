package com.soundos.dave.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.soundos.dave.R

data class PermissionStatusState(
    val micGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val writeSettingsGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val overlayGranted: Boolean = false
)

@Composable
fun PermissionOnboardingScreen(
    status: PermissionStatusState,
    onRequestMic: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestWriteSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.permissions_title),
            style = MaterialTheme.typography.headlineSmall
        )

        PermissionCard(
            title = stringResource(R.string.perm_mic_title),
            description = stringResource(R.string.perm_mic_desc),
            granted = status.micGranted,
            onGrant = onRequestMic
        )

        PermissionCard(
            title = stringResource(R.string.perm_notif_title),
            description = stringResource(R.string.perm_notif_desc),
            granted = status.notificationsGranted,
            onGrant = onRequestNotifications
        )

        PermissionCard(
            title = stringResource(R.string.perm_settings_title),
            description = stringResource(R.string.perm_settings_desc),
            granted = status.writeSettingsGranted,
            onGrant = onRequestWriteSettings
        )

        PermissionCard(
            title = stringResource(R.string.perm_overlay_title),
            description = stringResource(R.string.perm_overlay_desc),
            granted = status.overlayGranted,
            onGrant = onRequestOverlayPermission
        )

        PermissionCard(
            title = stringResource(R.string.perm_a11y_title),
            description = stringResource(R.string.perm_a11y_desc),
            granted = status.accessibilityEnabled,
            onGrant = onOpenAccessibilitySettings
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = stringResource(R.string.continue_to_app))
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (granted) {
                OutlinedButton(onClick = {}, enabled = false) {
                    Text(text = stringResource(R.string.permission_granted))
                }
            } else {
                Button(onClick = onGrant) {
                    Text(text = stringResource(R.string.grant_permission))
                }
            }
        }
    }
}
