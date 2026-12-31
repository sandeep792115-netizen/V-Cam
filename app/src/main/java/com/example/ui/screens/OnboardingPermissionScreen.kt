package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.VCamApertureMark
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SoftWhite

@Composable
fun OnboardingPermissionScreen(
    cameraGranted: Boolean,
    audioGranted: Boolean,
    permanentlyDeniedCamera: Boolean,
    onPermissionResult: (cameraGranted: Boolean, audioGranted: Boolean, storageGranted: Boolean) -> Unit,
    onProceed: () -> Unit
) {
    val context = LocalContext.current
    var askedOnce by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        askedOnce = true
        val cam = results[Manifest.permission.CAMERA] ?: cameraGranted
        val mic = results[Manifest.permission.RECORD_AUDIO] ?: audioGranted
        val storage = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            results[Manifest.permission.WRITE_EXTERNAL_STORAGE] ?: false
        } else true
        onPermissionResult(cam, mic, storage)
        if (cam) onProceed()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(0.5f))
            VCamApertureMark(
                modifier = Modifier.size(64.dp),
                accentColor = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "V-CAM",
                style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 5.sp),
                color = SoftWhite
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Direct Camera2 control. Zero cloud, zero tracking, complete privacy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedGrey
            )

            Spacer(modifier = Modifier.height(28.dp))

            PermissionRow(
                icon = Icons.Outlined.CameraAlt,
                title = "Camera Access",
                badge = if (cameraGranted) "READY" else "REQUIRED",
                description = "Required for live viewfinder preview, full-resolution stills, and video.",
                granted = cameraGranted
            )
            Spacer(modifier = Modifier.height(10.dp))
            PermissionRow(
                icon = Icons.Outlined.Mic,
                title = "Microphone",
                badge = if (audioGranted) "READY" else "OPTIONAL",
                description = "Used only when recording video sound or Live Photo audio.",
                granted = audioGranted
            )
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                Spacer(modifier = Modifier.height(10.dp))
                PermissionRow(
                    icon = Icons.Outlined.FolderOpen,
                    title = "Gallery Storage",
                    badge = "ANDROID 8/9",
                    description = "Needed on Android 8.1 & 9 to save captures automatically to V-CAM.",
                    granted = false
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Works 100% offline. Photos & videos never leave your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrey
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (permanentlyDeniedCamera || (askedOnce && !cameraGranted)) {
                Text(
                    text = "Camera permission is required to open the viewfinder. Grant access in system settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("open_settings_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("OPEN APP SETTINGS", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            Button(
                onClick = {
                    if (cameraGranted) {
                        onProceed()
                    } else {
                        launcher.launch(requiredPermissions)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = PureBlack
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("grant_permissions_button")
            ) {
                Text(
                    text = if (cameraGranted) "OPEN VIEWFINDER" else "ENABLE CAMERA",
                    style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 1.4.sp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    badge: String,
    description: String,
    granted: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeepCharcoal, RoundedCornerShape(8.dp))
            .border(1.dp, HairlineDivider, RoundedCornerShape(8.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else SoftWhite,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = SoftWhite)
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (granted) MaterialTheme.colorScheme.primary else MutedGrey
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(text = description, style = MaterialTheme.typography.bodySmall, color = MutedGrey)
        }
    }
}
