package ar.mimbi.selfie.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import ar.mimbi.selfie.R
import ar.mimbi.selfie.ui.icons.AppIcons
import ar.mimbi.selfie.util.PasswordUtils
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.net.toUri

@Composable
fun PasswordPromptDialog(
    passwordHash: String?,
    passwordSalt: String?,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var passwordInput by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var showError by remember { mutableStateOf(false) }
    var showResetInstructions by remember { mutableStateOf(false) }
    var isGracePeriodOver by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        delay(600.milliseconds)
        isGracePeriodOver = true
    }

    if (showResetInstructions) {
        AlertDialog(
            onDismissRequest = { showResetInstructions = false },
            title = { Text(stringResource(R.string.password_reset_title)) },
            text = {
                Text(stringResource(R.string.password_reset_text))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = "package:${context.packageName}".toUri()
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            // Fallback to general settings if details fails
                            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    }
                ) {
                    Text(stringResource(R.string.password_reset_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetInstructions = false }) {
                    Text(stringResource(R.string.btn_close))
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = {
            if (isGracePeriodOver) {
                onDismiss()
            }
        },
        title = { Text(stringResource(R.string.password_prompt_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.password_prompt_instruction),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                val isPasswordLimitReached = passwordInput.length >= 10
                val isInputError = showError || isPasswordLimitReached

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { input ->
                        if (input.all { char -> char.isDigit() }) {
                            if (input.length <= 10) {
                                passwordInput = input
                                showError = false
                            }
                        }
                    },
                    label = { Text(stringResource(R.string.password_field_label)) },
                    singleLine = true,
                    visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (PasswordUtils.verifyPassword(passwordInput, passwordSalt, passwordHash)) {
                                onSuccess()
                            } else {
                                showError = true
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                            Icon(
                                imageVector = if (isPasswordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                contentDescription = if (isPasswordVisible) stringResource(R.string.password_hide_desc) else stringResource(R.string.password_show_desc)
                            )
                        }
                    },
                    isError = isInputError,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        errorContainerColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isPasswordLimitReached) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.password_limit_reached),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (showError) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.password_incorrect),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { showResetInstructions = true },
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(stringResource(R.string.password_forgot))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (PasswordUtils.verifyPassword(passwordInput, passwordSalt, passwordHash)) {
                        onSuccess()
                    } else {
                        showError = true
                    }
                }
            ) {
                Text(stringResource(R.string.password_enter_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}
