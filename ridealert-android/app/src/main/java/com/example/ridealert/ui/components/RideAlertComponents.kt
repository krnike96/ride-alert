package com.example.ridealert.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ridealert.theme.AlertRed
import com.example.ridealert.theme.AmberBgDark
import com.example.ridealert.theme.AmberBgLight
import com.example.ridealert.theme.AmberBorderDark
import com.example.ridealert.theme.AmberBorderLight
import com.example.ridealert.theme.AmberTextDark
import com.example.ridealert.theme.AmberTextLight
import com.example.ridealert.theme.CriticalBgDark
import com.example.ridealert.theme.CriticalBgLight
import com.example.ridealert.theme.CriticalBorderDark
import com.example.ridealert.theme.CriticalBorderLight
import com.example.ridealert.theme.CriticalTextDark
import com.example.ridealert.theme.CriticalTextLight
import com.example.ridealert.theme.HealthyBgDark
import com.example.ridealert.theme.HealthyBgLight
import com.example.ridealert.theme.HealthyBorderDark
import com.example.ridealert.theme.HealthyBorderLight
import com.example.ridealert.theme.HealthyTextDark
import com.example.ridealert.theme.HealthyTextLight
import com.example.ridealert.theme.LocalRideAlertIsDark
import com.example.ridealert.theme.NeutralBgDark
import com.example.ridealert.theme.NeutralBgLight
import com.example.ridealert.theme.NeutralBorderDark
import com.example.ridealert.theme.NeutralBorderLight
import com.example.ridealert.theme.NeutralTextDark
import com.example.ridealert.theme.NeutralTextLight
import com.example.ridealert.theme.PureWhite
import com.example.ridealert.theme.RideAlertSpacing

enum class StatusTone {
    AMBER,
    CRITICAL,
    HEALTHY,
    NEUTRAL
}

private data class ToneColors(
    val background: Color,
    val border: Color,
    val content: Color
)

@Composable
private fun statusToneColors(tone: StatusTone): ToneColors {
    val isDark = LocalRideAlertIsDark.current
    return when (tone) {
        StatusTone.AMBER -> if (isDark) {
            ToneColors(AmberBgDark, AmberBorderDark, AmberTextDark)
        } else {
            ToneColors(AmberBgLight, AmberBorderLight, AmberTextLight)
        }
        StatusTone.CRITICAL -> if (isDark) {
            ToneColors(CriticalBgDark, CriticalBorderDark, CriticalTextDark)
        } else {
            ToneColors(CriticalBgLight, CriticalBorderLight, CriticalTextLight)
        }
        StatusTone.HEALTHY -> if (isDark) {
            ToneColors(HealthyBgDark, HealthyBorderDark, HealthyTextDark)
        } else {
            ToneColors(HealthyBgLight, HealthyBorderLight, HealthyTextLight)
        }
        StatusTone.NEUTRAL -> if (isDark) {
            ToneColors(NeutralBgDark, NeutralBorderDark, NeutralTextDark)
        } else {
            ToneColors(NeutralBgLight, NeutralBorderLight, NeutralTextLight)
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val colors = statusToneColors(tone)
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .background(colors.background, shape)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.content,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.content
        )
    }
}

@Composable
fun SyncBadge(
    pendingCount: Int,
    modifier: Modifier = Modifier
) {
    if (pendingCount > 0) {
        StatusPill(
            text = "$pendingCount pending sync",
            tone = StatusTone.AMBER,
            icon = Icons.Outlined.CloudQueue,
            modifier = modifier
        )
    } else {
        StatusPill(
            text = "All synced",
            tone = StatusTone.HEALTHY,
            icon = Icons.Outlined.CloudDone,
            modifier = modifier
        )
    }
}

@Composable
fun StatusBanner(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = statusToneColors(tone)
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background, shape)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = RideAlertSpacing.md, vertical = RideAlertSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RideAlertSpacing.sm)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.content,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.content,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = colors.content,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    contentPadding: PaddingValues = PaddingValues(RideAlertSpacing.lg),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun ReadinessRow(
    title: String,
    subtitle: String,
    statusLabel: String,
    tone: StatusTone,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = RideAlertSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RideAlertSpacing.md)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        } else {
            StatusPill(text = statusLabel, tone = tone)
        }
    }
}

@Composable
fun RideAlertPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    minHeight: androidx.compose.ui.unit.Dp = RideAlertSpacing.minTouchTarget
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(RideAlertSpacing.sm))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun RideAlertSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RideAlertSpacing.minTouchTarget)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun RideAlertDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: androidx.compose.ui.unit.Dp = RideAlertSpacing.minTouchTarget
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = AlertRed,
            contentColor = PureWhite
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun EmptyStateView(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = RideAlertSpacing.xxl, horizontal = RideAlertSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RideAlertSpacing.sm)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(999.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(RideAlertSpacing.xs))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(RideAlertSpacing.sm))
            RideAlertSecondaryButton(
                text = actionLabel,
                onClick = onAction,
                modifier = Modifier.fillMaxWidth(0.6f)
            )
        }
    }
}
