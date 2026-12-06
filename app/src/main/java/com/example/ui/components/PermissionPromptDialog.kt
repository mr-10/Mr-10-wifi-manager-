package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing

@Composable
fun PermissionPromptDialog(
    isPermanentlyDenied: Boolean,
    onRequestPermissions: (Array<String>) -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMr10Colors.current

    val permissionsToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    } else {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(Radii.tile),
        icon = {
            Surface(
                color = colors.accentSoft,
                shape = RoundedCornerShape(Radii.input),
                border = BorderStroke(1.dp, colors.border)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiFind,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier
                        .padding(Spacing.md)
                        .size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.perm_title),
                style = Mr10Type.Title,
                color = colors.text
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    text = if (isPermanentlyDenied) {
                        "Wi-Fi inspection permissions were blocked by Android. Open App Settings to allow Location & Nearby devices so Mr. 10 WiFi can auto-detect your router gateway."
                    } else {
                        stringResource(R.string.perm_body)
                    },
                    style = Mr10Type.Body,
                    color = colors.textMuted
                )
                Surface(
                    color = colors.surfaceAlt,
                    shape = RoundedCornerShape(Radii.input),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Text(
                            text = "Local-only detection · Never shares location off-device",
                            style = Mr10Type.Caption,
                            color = colors.text
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isPermanentlyDenied) {
                        onOpenAppSettings()
                    } else {
                        onRequestPermissions(permissionsToRequest)
                    }
                },
                shape = RoundedCornerShape(Radii.pill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("grant_wifi_permission_button")
            ) {
                Text(
                    if (isPermanentlyDenied) "Open App Settings" else stringResource(R.string.perm_grant)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("skip_wifi_permission_button")
            ) {
                Text(
                    text = stringResource(R.string.perm_skip),
                    color = colors.textMuted
                )
            }
        }
    )
}
