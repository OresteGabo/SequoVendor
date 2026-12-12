package dev.orestegabo.sequovendor.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.components.VendorInlineError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import sequovendor.shared.generated.resources.*

@Composable
fun TestAccountLoginEntry(
    available: suspend () -> Boolean,
    onSignIn: suspend (String, String) -> Unit,
    modifier: Modifier = Modifier,
    canOpen: Boolean = true,
) {
    var enabled by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        try {
            enabled = available()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            enabled = false
        }
    }
    if (!enabled) return
    TextButton(
        enabled = canOpen,
        onClick = {
            open = true
            failed = false
        },
        modifier = modifier,
    ) {
        Text(appText(Res.string.auth_test_account_open))
    }
    if (!open) return

    val focusManager = LocalFocusManager.current
    val canSubmit = !busy && username.isNotBlank() && password.isNotBlank()

    fun dismiss() {
        if (busy) return
        open = false
        password = ""
    }

    fun submit() {
        if (!canSubmit) return
        focusManager.clearFocus()
        busy = true
        failed = false
        scope.launch {
            try {
                onSignIn(username.trim(), password)
                open = false
                password = ""
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = ::dismiss,
        modifier = Modifier.imePadding(),
        title = { Text(appText(Res.string.auth_test_account_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(appText(Res.string.auth_test_account_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        failed = false
                    },
                    modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                    label = { Text(appText(Res.string.auth_test_account_username)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false, imeAction = ImeAction.Next,
                    ),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        failed = false
                    },
                    modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                    label = { Text(appText(Res.string.auth_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                if (failed) {
                    VendorInlineError(
                        appText(Res.string.auth_test_account_failed),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSubmit, onClick = ::submit) {
                Text(
                    appText(if (busy) Res.string.auth_signing_in else Res.string.auth_test_account_submit),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = ::dismiss) { Text(appText(Res.string.auth_local_test_cancel)) }
        },
    )
}
