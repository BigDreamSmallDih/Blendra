package com.blendra.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.mcp.RelayClient
import com.blendra.app.mcp.RelaySettings

/** Human readable connection state for the dialog and header. */
fun statusText(s: RelayClient.Status): String = when (s) {
    RelayClient.Status.Off -> "Not connected"
    RelayClient.Status.Connecting -> "Connecting..."
    RelayClient.Status.Connected -> "Connected"
    is RelayClient.Status.Retrying -> "Retrying: ${s.reason}"
}

/** Address + token of the relay server and a connect / disconnect button. */
@Composable
fun ClaudeConnectionDialog(
    initialUrl: String,
    initialToken: String,
    status: RelayClient.Status,
    onConnect: (url: String, token: String) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }
    val urlError = if (url.isBlank()) null else RelaySettings.validateUrl(url)
    val active = status != RelayClient.Status.Off
    val canConnect = url.isNotBlank() && urlError == null && token.trim().length >= 24

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect Claude", fontSize = 16.sp) },
        text = {
            Column {
                Text(statusText(status), fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Server address (wss://...)") },
                    singleLine = true,
                    isError = urlError != null,
                    supportingText = { urlError?.let { Text(it) } },
                    enabled = !active,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Device token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    enabled = !active,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Claude can add, move and delete objects while this is on. Deleting always asks you first, " +
                        "and every change can be undone. It works only while the app is open.",
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            if (active) TextButton(onClick = onDisconnect) { Text("Disconnect") }
            else TextButton(onClick = { onConnect(url.trim(), token.trim()) }, enabled = canConnect) { Text("Connect") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Asks whether Claude may do something destructive. */
@Composable
fun ClaudeConfirmDialog(prompt: String, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text("Claude asks", fontSize = 16.sp) },
        text = { Text(prompt, fontSize = 13.sp) },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text("Allow") } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text("Deny") } },
    )
}
