package com.noircam.app.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.noircam.app.domain.model.CameraFilter
import com.noircam.app.presentation.theme.NoirPalette
import com.noircam.app.presentation.theme.NoirType

@Composable
fun FilterStripBar(
    selectedFilter: CameraFilter,
    onSelectFilter: (CameraFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CameraFilter.entries.forEach { filter ->
            val selected = filter == selectedFilter
            val scale by animateFloatAsState(
                targetValue = if (selected) 1.06f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "filterScale"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) NoirPalette.CameraAccent else NoirPalette.GlassStroke,
                label = "filterBorder"
            )
            val shape = RoundedCornerShape(14.dp)

            Column(
                modifier = Modifier
                    .pressable(onClick = { onSelectFilter(filter) }, scaleDown = 0.94f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 64.dp)
                        .clip(shape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    lerp(filter.swatchColor, Color.White, 0.18f),
                                    filter.swatchColor,
                                    lerp(filter.swatchColor, Color.Black, 0.45f)
                                )
                            ),
                            shape
                        )
                        .border(if (selected) 2.dp else 1.dp, borderColor, shape)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = filter.label,
                    style = NoirType.MonoSmall,
                    color = if (selected) NoirPalette.CameraAccent else NoirPalette.TextSecondary
                )
            }
        }
    }
}
