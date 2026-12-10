package com.noircam.app.presentation.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.noircam.app.presentation.theme.MonoTechnicalStyle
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
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(NoirPalette.SurfaceElevated)
                .border(1.dp, NoirPalette.BorderHairline, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = "Camera Access",
                tint = NoirPalette.TextPrimary,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "NOIRCAM SYSTEM ACCESS",
            style = MonoTechnicalStyle,
            color = NoirPalette.TextPrimary
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Izinkan akses kamera dan mikrofon untuk mendeteksi kapabilitas sensor (4K, EIS, OIS, HDR) serta mulai mengambil foto dan video.",
            style = MaterialTheme.typography.bodyMedium,
            color = NoirPalette.TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(26.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(NoirPalette.TextPrimary)
                .clickable(onClick = onRequestPermission)
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text(
                text = "GRANT ACCESS",
                style = MonoTechnicalStyle,
                color = NoirPalette.Background
            )
        }
    }
}
