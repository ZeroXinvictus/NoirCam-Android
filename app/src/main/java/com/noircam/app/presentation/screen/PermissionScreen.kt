package com.noircam.app.presentation.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noircam.app.presentation.theme.NoirPalette

@Composable
fun PermissionScreen(
    onRequestPermission: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirPalette.Background)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(NoirPalette.SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = "Akses Kamera",
                tint = NoirPalette.CameraAccent,
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Izin Akses NoirCam",
            style = MaterialTheme.typography.titleLarge,
            color = NoirPalette.TextPrimary
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Izinkan akses kamera dan mikrofon untuk mendeteksi fitur perangkat (0.5x, 4K, Live Photo, OIS/EIS, Mode Malam) serta mulai mengambil foto dan video.",
            style = MaterialTheme.typography.bodyMedium,
            color = NoirPalette.TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(NoirPalette.CameraAccent)
                .clickable(onClick = onRequestPermission)
                .padding(horizontal = 28.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Izinkan Kamera",
                style = MaterialTheme.typography.labelLarge,
                color = NoirPalette.Background
            )
        }
    }
}
