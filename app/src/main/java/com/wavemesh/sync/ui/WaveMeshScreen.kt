package com.wavemesh.sync.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wavemesh.sync.audio.SpeakerProfile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaveMeshScreen(viewModel: WaveMeshViewModel) {
    val speakers by viewModel.speakers.collectAsState()
    val auracastSupported by viewModel.auracastSupported.collectAsState()
    val broadcastActive by viewModel.broadcastActive.collectAsState()

    var broadcastName by remember { mutableStateOf("WaveMesh Room") }
    var passphrase by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("WaveMesh Multi-Speaker Sync", fontWeight = FontWeight.SemiBold) },
                actions = {
                    TextButton(onClick = { viewModel.scanConnectedSpeakers() }) {
                        Text("Scan BT")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (auracastSupported)
                                "LE Audio Auracast Broadcast Ready"
                            else
                                "Classic A2DP / Multi-Phone LAN Sync Mode",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = broadcastName,
                            onValueChange = { broadcastName = it },
                            label = { Text("Broadcast Name") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Optional Broadcast Code") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                viewModel.toggleAuracastBroadcast(
                                    enable = !broadcastActive,
                                    broadcastName = broadcastName,
                                    passphrase = passphrase.ifBlank { null }
                                )
                            },
                            enabled = auracastSupported,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (broadcastActive) "Stop Auracast Broadcast" else "Start Auracast Broadcast")
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Paired Speakers & Delay Calibration",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(speakers, key = { it.id }) { speaker ->
                SpeakerCalibrationCard(
                    speaker = speaker,
                    onTrimChange = { viewModel.adjustSpeakerTrim(speaker.id, it) },
                    onPing = { viewModel.playCalibrationPing(speaker) }
                )
            }
        }
    }
}

@Composable
private fun SpeakerCalibrationCard(
    speaker: SpeakerProfile,
    onTrimChange: (Int) -> Unit,
    onPing: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(speaker.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${speaker.codec.label} · Base ${speaker.baseLatencyMs} ms · Trim ${speaker.trimMs} ms",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onPing) {
                    Text("Ping")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Slider(
                value = speaker.trimMs.toFloat(),
                onValueChange = { onTrimChange(it.toInt()) },
                valueRange = -100f..100f
            )
        }
    }
}
