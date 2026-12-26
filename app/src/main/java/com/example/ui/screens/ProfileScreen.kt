package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.sync.BackendConnectionState
import com.example.ui.TripMateUiState
import com.example.ui.components.AvatarCircle
import com.example.ui.components.CenteredMaxWidthColumn
import com.example.ui.theme.ThemePreference
import com.example.ui.theme.TripMateThemeTokens

@Composable
fun ProfileScreen(
    uiState: TripMateUiState,
    onUpdateDisplayName: (String) -> Unit,
    onOpenAuthPreview: () -> Unit,
    onOpenSyncStatus: () -> Unit,
    onThemeChanged: (ThemePreference) -> Unit,
    onRemoveSampleData: () -> Unit,
    onRestoreSampleData: () -> Unit,
) {
    var showEditNameDialog by remember { mutableStateOf(false) }
    var nameInput by remember(uiState.userProfile.displayName) { mutableStateOf(uiState.userProfile.displayName) }
    val ext = TripMateThemeTokens.colors

    CenteredMaxWidthColumn {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val isCloudConnected = uiState.backendStatus.connectionState == BackendConnectionState.SUPABASE_CONNECTED
            item {
                Column {
                    Text("Account & Settings", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        if (isCloudConnected) "Local profile • Supabase sync active"
                        else "Local profile • Offline Room storage only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Profile Card
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AvatarCircle(uiState.userProfile.displayName, 0xFF0A724F, size = 56.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(uiState.userProfile.displayName, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Local Workspace Profile",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { showEditNameDialog = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit display name")
                            }
                        }

                        ContactStatusRow(
                            icon = Icons.Rounded.Email,
                            label = "Email",
                            value = uiState.userProfile.email.ifBlank { "Not added" },
                            verified = uiState.userProfile.isEmailVerified,
                        )
                        ContactStatusRow(
                            icon = Icons.Rounded.Phone,
                            label = "Phone",
                            value = uiState.userProfile.phoneNumber.ifBlank { "Not added" },
                            verified = uiState.userProfile.isPhoneVerified,
                        )

                        Button(
                            onClick = onOpenAuthPreview,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Edit Local Contact Details")
                        }
                    }
                }
            }

            // Backend & Sync Status
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenSyncStatus),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            if (isCloudConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            null,
                            tint = if (isCloudConnected) ext.owedText else ext.sampleText,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (isCloudConnected) "Supabase Sync Connected" else "Storage & Sync Status",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                uiState.backendStatus.connectionState.label + " • Tap to inspect or sync",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Sample Data Management
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Science, null, tint = ext.sampleText, modifier = Modifier.size(20.dp))
                            Text("Sample Data Management", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "\"Gujarat Trip 2026\" with 5 sample friends is kept strictly separate from real groups you create.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (uiState.hasSampleData) {
                                OutlinedButton(
                                    onClick = onRemoveSampleData,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Remove Sample")
                                }
                            } else {
                                Button(
                                    onClick = onRestoreSampleData,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Restore Gujarat Trip")
                                }
                            }
                        }
                    }
                }
            }

            // Appearance
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = uiState.themePreference == pref,
                                    onClick = { onThemeChanged(pref) },
                                    label = {
                                        Text(
                                            when (pref) {
                                                ThemePreference.LIGHT -> "Light"
                                                ThemePreference.DARK -> "Dark"
                                                ThemePreference.SYSTEM -> "System"
                                            }
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Architecture note
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Rounded.Storage, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            if (isCloudConnected) {
                                "TripMate stores data offline in Room and synchronizes shared groups via Supabase — no Firebase, Gemini, or external auth services."
                            } else {
                                "TripMate runs locally with Room and connects to Supabase once SUPABASE_URL and SUPABASE_ANON_KEY are added in AI Studio Secrets. No Firebase, Gemini, or external auth services."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Edit Display Name") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateDisplayName(nameInput)
                        showEditNameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ContactStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    verified: Boolean,
) {
    val ext = TripMateThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
        Surface(
            color = if (verified) ext.owedContainer else ext.sampleContainer,
            shape = RoundedCornerShape(999.dp),
        ) {
            Text(
                text = if (verified) "Verified" else "Unverified",
                style = MaterialTheme.typography.labelSmall,
                color = if (verified) ext.owedText else ext.sampleText,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}
