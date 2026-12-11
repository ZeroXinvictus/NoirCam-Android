package com.noircam.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CapabilityState
import com.noircam.app.domain.model.DeviceCapabilityReport
import com.noircam.app.domain.model.FeatureKey
import com.noircam.app.presentation.theme.NoirPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HardwareInspectorSheet(
    report: DeviceCapabilityReport,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spec = report.spec

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirPalette.Surface,
        contentColor = NoirPalette.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle(color = NoirPalette.BorderHairline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Dukungan Hardware",
                    style = MaterialTheme.typography.titleLarge,
                    color = NoirPalette.TextPrimary
                )
                Text(
                    text = "${report.unlockedCount}/${report.totalCount} Terbuka",
                    style = MaterialTheme.typography.labelLarge,
                    color = NoirPalette.UnlockedGreen
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(NoirPalette.SurfaceCard)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecRow("Lensa Aktif", "${spec.lensFacingLabel} (ID ${spec.cameraId})")
                SpecRow("Camera2 Level", spec.hardwareLevel)
                SpecRow("Sensor", spec.megapixels)
                SpecRow("Optik", "${spec.aperture} · ${spec.focalLength}")
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Status Fitur Lock / Unlock",
                style = MaterialTheme.typography.titleMedium,
                color = NoirPalette.TextPrimary
            )

            Spacer(modifier = Modifier.height(10.dp))

            FeatureKey.entries.forEach { key ->
                val capState = report.stateOf(key)
                CapabilityAuditCard(key = key, state = capState)
                Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = NoirPalette.TextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = NoirPalette.TextPrimary)
    }
}

@Composable
private fun CapabilityAuditCard(
    key: FeatureKey,
    state: CapabilityState
) {
    val unlocked = state.isUnlocked
    val desc = when (state) {
        is CapabilityState.Unlocked -> state.detail
        is CapabilityState.Locked -> state.reason
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (unlocked) NoirPalette.SurfaceCard else NoirPalette.LockedSurface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(
                    if (unlocked) NoirPalette.UnlockedGreen else NoirPalette.LockedText,
                    CircleShape
                )
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = key.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (unlocked) NoirPalette.TextPrimary else NoirPalette.LockedText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = NoirPalette.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = if (unlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
            contentDescription = if (unlocked) "Terbuka" else "Terkunci",
            tint = if (unlocked) NoirPalette.UnlockedGreen else NoirPalette.LockedText,
            modifier = Modifier.size(16.dp)
        )
    }
}
