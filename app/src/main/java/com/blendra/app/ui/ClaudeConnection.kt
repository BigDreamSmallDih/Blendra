package com.blendra.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
fun statusText(s: RelayClient.Status, t: Strings): String = when (s) {
    RelayClient.Status.Off -> t.notConnected
    RelayClient.Status.Connecting -> t.connecting
    RelayClient.Status.Connected -> t.connected
    is RelayClient.Status.Retrying -> t.retryingWith(s.reason)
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
    signedInEmail: String = "",
    signingIn: Boolean = false,
    signInError: String? = null,
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }
    val t = LocalStrings.current
    // After a Google sign-in the app already holds the address and the account's token, so nothing needs typing.
    val signedIn = signedInEmail.isNotBlank()
    val useUrl = if (signedIn) initialUrl else url
    val useToken = if (signedIn) initialToken else token
    val urlError = if (useUrl.isBlank()) null else RelaySettings.validateUrl(useUrl)
    val active = status != RelayClient.Status.Off
    val canConnect = useUrl.isNotBlank() && urlError == null && useToken.trim().length >= 24

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t.mcpTitle, fontSize = 16.sp) },
        text = {
            Column {
                Text(statusText(status, t), fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                if (signedInEmail.isNotBlank()) {
                    Text("${t.signedInAs} $signedInEmail", fontSize = 13.sp)
                    TextButton(onClick = onSignOut, enabled = !signingIn) { Text(t.signOut) }
                } else {
                    Button(onClick = onSignIn, enabled = !signingIn && !active) {
                        Text(if (signingIn) t.signingIn else t.signInGoogle)
                    }
                    signInError?.let { Text("${t.signInFailed}: $it", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.height(6.dp))
                    Text(t.orManual, fontSize = 11.sp, color = BlenderColors.TextDim)
                }
                if (!signedIn) {
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(t.serverAddress) },
                    singleLine = true,
                    isError = urlError != null,
                    supportingText = { urlError?.let { Text(it) } },
                    enabled = !active,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(t.deviceToken) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    enabled = !active,
                )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    t.mcpInfo,
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            if (active) TextButton(onClick = onDisconnect) { Text(t.disconnect) }
            else TextButton(onClick = { onConnect(useUrl.trim(), useToken.trim()) }, enabled = canConnect) { Text(t.connect) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t.close) } },
    )
}

/** Asks whether Claude may do something destructive. */
@Composable
fun ClaudeConfirmDialog(prompt: String, onAnswer: (Boolean) -> Unit) {
    val t = LocalStrings.current
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        title = { Text(t.mcpAsks, fontSize = 16.sp) },
        text = { Text(prompt, fontSize = 13.sp) },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text(t.allow) } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text(t.deny) } },
    )
}
