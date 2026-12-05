package com.soundos.dave.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundos.dave.R
import com.soundos.dave.stt.SttMode
import com.soundos.dave.ui.dave.DaveCharacterCanvas
import com.soundos.dave.ui.dave.DaveStateMachine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: DaveUiState,
    daveStateMachine: DaveStateMachine,
    isSpeaking: Boolean,
    mouthLevel: Float,
    onSubmitText: (String) -> Unit,
    onTapSpeak: () -> Unit,
    onTapDave: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleOfflineStt: () -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onOpenPermissions: () -> Unit,
    onConfirmDangerous: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }

    uiState.pendingConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { onConfirmDangerous(false) },
            title = { Text(stringResource(R.string.confirm_title)) },
            text = { Text(pending.prompt) },
            confirmButton = {
                Button(onClick = { onConfirmDangerous(true) }) {
                    Text(stringResource(R.string.confirm_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { onConfirmDangerous(false) }) {
                    Text(stringResource(R.string.confirm_no))
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    AssistChip(
                        onClick = onToggleLanguage,
                        label = { Text(if (uiState.languageHint.startsWith("ar")) "AR-EG" else "EN-US") }
                    )
                    IconButton(onClick = onOpenPermissions) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = stringResource(R.string.permissions_title)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Desktop-matched dark floating Dave Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF13161C), Color(0xFF171B23))
                        )
                    )
                    .border(1.dp, Color(0xFF262C38), RoundedCornerShape(22.dp))
                    .padding(vertical = 12.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Desktop-style white Speech Bubble above Dave
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF6F8FC),
                        shadowElevation = 6.dp
                    ) {
                        Text(
                            text = uiState.speechBubbleText,
                            color = Color(0xFF1B202C),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    DaveCharacterCanvas(
                        stateMachine = daveStateMachine,
                        isSpeaking = isSpeaking,
                        mouthLevel = mouthLevel,
                        onTapDave = onTapDave
                    )

                    val statusLabel = when (uiState.status) {
                        AssistantStatus.IDLE -> stringResource(R.string.state_idle)
                        AssistantStatus.LISTENING -> stringResource(R.string.state_listening)
                        AssistantStatus.THINKING -> stringResource(R.string.state_thinking)
                        AssistantStatus.SPEAKING -> stringResource(R.string.state_speaking)
                        AssistantStatus.ERROR -> stringResource(R.string.state_error)
                        AssistantStatus.NEEDS_PERMISSION -> stringResource(R.string.state_needs_permission)
                    }
                    Text(
                        text = "$statusLabel • ${stringResource(R.string.tap_dave_hint)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF7FE3FF)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Mode chips: Offline STT, Wake Word BG, Floating Desktop Dave
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.sttMode == SttMode.ON_DEVICE_OFFLINE,
                    onClick = onToggleOfflineStt,
                    label = { Text(stringResource(R.string.offline_stt)) }
                )
                FilterChip(
                    selected = uiState.backgroundListening,
                    onClick = { onToggleBackgroundService(!uiState.backgroundListening) },
                    label = { Text(stringResource(R.string.wake_word_bg)) }
                )
                FilterChip(
                    selected = uiState.floatingOverlayEnabled,
                    onClick = { onToggleFloatingOverlay(!uiState.floatingOverlayEnabled) },
                    label = { Text(stringResource(R.string.floating_dave)) }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onTapSpeak) {
                    Icon(Icons.Default.Mic, contentDescription = stringResource(R.string.tap_to_speak))
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.command_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSubmitText(inputText)
                                inputText = ""
                            }
                        }
                    )
                )

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSubmitText(inputText)
                            inputText = ""
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.send_command)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(4.dp))

            if (uiState.history.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_history),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(uiState.history) { entry ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${entry.inputText}  [${entry.intent}]",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = entry.responseMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (entry.success) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
