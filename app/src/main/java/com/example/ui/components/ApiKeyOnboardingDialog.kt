package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.TvAccentBlue
import com.example.ui.theme.TvBearRed
import com.example.ui.theme.TvBlack
import com.example.ui.theme.TvBorderSubtle
import com.example.ui.theme.TvPillSurface
import com.example.ui.theme.TvSurfaceElevated
import com.example.ui.theme.TvTextPrimary
import com.example.ui.theme.TvTextSecondary

@Composable
fun ApiKeyOnboardingDialog(
    initialKey: String,
    isFirstLaunch: Boolean,
    isVerifying: Boolean,
    error: String?,
    onVerifyAndSave: (String) -> Unit,
    onSaveWithoutVerify: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var keyInput by remember(initialKey) { mutableStateOf(initialKey) }
    var showKey by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isFirstLaunch) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isFirstLaunch,
            dismissOnClickOutside = !isFirstLaunch,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 480.dp)
                .border(1.dp, TvBorderSubtle, RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp),
            color = TvBlack,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BrandMarkLogo(tint = TvTextPrimary)
                        Text(
                            text = stringResource(R.string.api_key_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = TvTextPrimary,
                        )
                    }
                    if (!isFirstLaunch) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("api_key_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.settings_close_cd),
                                tint = TvTextPrimary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.api_key_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvTextSecondary,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(TvSurfaceElevated)
                        .border(1.dp, TvBorderSubtle, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.api_key_docs_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = TvAccentBlue,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.api_key_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = TvTextPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.api_key_placeholder),
                            color = TvTextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = TvTextSecondary,
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(R.string.api_key_show_cd),
                                tint = TvTextSecondary,
                            )
                        }
                    },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TvTextPrimary,
                        unfocusedBorderColor = TvBorderSubtle,
                        focusedContainerColor = TvSurfaceElevated,
                        unfocusedContainerColor = TvSurfaceElevated,
                        focusedTextColor = TvTextPrimary,
                        unfocusedTextColor = TvTextPrimary,
                        cursorColor = TvTextPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input_field"),
                )

                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = TvBearRed,
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Primary Verify & Connect Button
                val canSubmit = keyInput.trim().isNotEmpty() && !isVerifying
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (canSubmit) TvTextPrimary else TvPillSurface)
                        .clickable(enabled = canSubmit) { onVerifyAndSave(keyInput) }
                        .padding(vertical = 13.dp)
                        .testTag("api_key_connect_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isVerifying) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                color = TvTextPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.api_key_verifying),
                                style = MaterialTheme.typography.labelLarge,
                                color = TvTextPrimary,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.api_key_connect),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canSubmit) TvBlack else TvTextSecondary,
                        )
                    }
                }

                // Secondary fallback if user's network/key endpoint differs or offline
                if (error != null && keyInput.trim().isNotEmpty() && !isVerifying) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, TvBorderSubtle, RoundedCornerShape(10.dp))
                            .clickable { onSaveWithoutVerify(keyInput) }
                            .padding(vertical = 11.dp)
                            .testTag("api_key_save_anyway_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.api_key_save_continue),
                            style = MaterialTheme.typography.labelLarge,
                            color = TvTextPrimary,
                        )
                    }
                }
            }
        }
    }
}
