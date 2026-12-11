package com.noircam.app.presentation.screen

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noircam.app.presentation.components.glass
import com.noircam.app.presentation.components.pressable
import com.noircam.app.presentation.theme.NoirPalette
import com.noircam.app.presentation.theme.NoirType

@Composable
fun PermissionScreen(
    onRequestPermission: () -> Unit
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(520),
        label = "permissionEnter"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.6f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "permissionIcon"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF14110A), NoirPalette.Background, NoirPalette.Background)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 24.dp)
                .graphicsLayer { alpha = progress },
            horizontalAlignment = Alignment.Start
        ) {
            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
                    .glass(CircleShape)
                    .background(NoirPalette.CameraAccentSoft, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = "Akses Kamera",
                    tint = NoirPalette.CameraAccent,
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "NOIRCAM",
                style = NoirType.MonoLabel,
                color = NoirPalette.CameraAccent
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Kamera yang membaca\nkemampuan perangkatmu.",
                style = MaterialTheme.typography.headlineMedium,
                color = NoirPalette.TextPrimary
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Izinkan kamera dan mikrofon agar NoirCam bisa mendeteksi fitur yang benar-benar didukung hardware kamu, lalu memotret dan merekam.",
                style = MaterialTheme.typography.bodyMedium,
                color = NoirPalette.TextSecondary
            )

            Spacer(modifier = Modifier.height(28.dp))

            PermissionPoint(
                icon = Icons.Outlined.Tune,
                title = "Fitur sesuai hardware",
                subtitle = "0.5x, 4K, OIS/EIS, HDR, dan Mode Malam otomatis terbuka jika didukung."
            )
            Spacer(modifier = Modifier.height(12.dp))
            PermissionPoint(
                icon = Icons.Outlined.GraphicEq,
                title = "Video dengan suara",
                subtitle = "Mikrofon hanya dipakai saat kamu merekam video."
            )

            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressable(onClick = onRequestPermission, scaleDown = 0.97f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(NoirPalette.CameraAccent)
                    .padding(vertical = 17.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Izinkan Akses",
                    style = MaterialTheme.typography.titleMedium,
                    color = NoirPalette.Background,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PermissionPoint(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = NoirPalette.CameraAccent,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NoirPalette.TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NoirPalette.TextSecondary
            )
        }
    }
}
