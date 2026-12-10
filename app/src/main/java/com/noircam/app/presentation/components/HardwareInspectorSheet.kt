package com.noircam.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.noircam.app.presentation.theme.MonoTechnicalStyle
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
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HARDWARE CAPABILITY AUDIT",
                    style = MonoTechnicalStyle,
                    color = NoirPalette.TextSecondary
                )
                Text(
                    text = "${report.unlockedCount}/${report.totalCount} UNLOCKED",
                    style = MonoTechnicalStyle,
                    color = NoirPalette.UnlockedDot
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Sensor Summary Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(NoirPalette.SurfaceElevated)
                    .border(1.dp, NoirPalette.BorderHairline, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpecLine("LENS / ID", "${spec.lensFacingLabel} (Camera ${spec.cameraId})")
                SpecLine("CAMERA2 LEVEL", spec.hardwareLevel)
                SpecLine("SENSOR ARRAY", spec.megapixels)
                SpecLine("OPTICS", "${spec.aperture}  |  ${spec.focalLength}")
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "FEATURE LOCK / UNLOCK MATRIX",
                style = MonoTechnicalStyle,
                color = NoirPalette.TextSecondary
            )

            Spacer(modifier = Modifier.height(8.dp))

            FeatureKey.entries.forEach { key ->
                val capState = report.stateOf(key)
                CapabilityAuditRow(key = key, state = capState)
                Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SpecLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MonoTechnicalStyle, color = NoirPalette.TextMuted)
        Text(text = value, style = MonoTechnicalStyle, color = NoirPalette.TextPrimary)
    }
}

@Composable
private fun CapabilityAuditRow(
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
            .clip(RoundedCornerShape(8.dp))
            .background(if (unlocked) NoirPalette.SurfaceElevated else NoirPalette.LockedSurface)
            .border(
                width = 1.dp,
                color = if (unlocked) NoirPalette.BorderHairline else NoirPalette.LockedBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(
                    if (unlocked) NoirPalette.UnlockedDot else NoirPalette.LockedDot,
                    CircleShape
                )
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = key.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (unlocked) NoirPalette.TextPrimary else NoirPalette.LockedText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = NoirPalette.TextMuted
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = if (unlocked) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
            contentDescription = if (unlocked) "Unlocked" else "Locked",
            tint = if (unlocked) NoirPalette.UnlockedDot else NoirPalette.LockedText,
            modifier = Modifier.size(15.dp)
        )
    }
}
