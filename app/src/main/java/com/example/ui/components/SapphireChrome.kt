package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ROUTE_RECEIVE
import com.example.ROUTE_SEND
import com.example.ui.theme.LightBg
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LightPrimaryContainer
import com.example.ui.theme.LightSecondary
import com.example.ui.theme.LightTertiary
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.RoyalBlueVibrant
import com.example.ui.theme.SapphireBg
import com.example.ui.theme.SapphireGlowMid
import com.example.ui.theme.SapphireGlowTop
import com.example.ui.theme.TextPrimaryLight
import com.example.ui.theme.TextSecondaryLight

data class FloatingNavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Atmospheric deep sapphire radial glow + subtle architectural grid backdrop
 * inspired by modern dark fintech / royal-blue UI design.
 */
@Composable
fun SapphireAtmosphericBackdrop(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        if (isDarkTheme) {
            drawRect(color = SapphireBg)

            // Upper radial sapphire aura
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SapphireGlowTop.copy(alpha = 0.62f),
                        SapphireGlowMid.copy(alpha = 0.36f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.52f, h * 0.06f),
                    radius = w * 1.15f
                )
            )

            // Secondary subtle diagonal deep indigo highlight
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        RoyalBlueVibrant.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.15f, h * 0.55f),
                    radius = w * 0.85f
                )
            )

            // Architectural micro-grid lines fading into deep navy
            val cellSize = 68.dp.toPx()
            val gridStroke = 0.75.dp.toPx()
            val maxGridY = h * 0.65f
            var x = cellSize
            while (x < w) {
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.055f),
                            Color.White.copy(alpha = 0.015f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = maxGridY
                    ),
                    start = Offset(x, 0f),
                    end = Offset(x, maxGridY),
                    strokeWidth = gridStroke
                )
                x += cellSize
            }
            var y = cellSize
            while (y < maxGridY) {
                val fade = (1f - (y / maxGridY)).coerceIn(0f, 1f)
                drawLine(
                    color = Color.White.copy(alpha = 0.05f * fade),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = gridStroke
                )
                y += cellSize
            }

            // Sparse atmospheric micro-dots
            val starOffsets = listOf(
                Offset(0.14f, 0.09f),
                Offset(0.83f, 0.07f),
                Offset(0.28f, 0.18f),
                Offset(0.71f, 0.21f),
                Offset(0.09f, 0.31f),
                Offset(0.91f, 0.29f),
                Offset(0.47f, 0.13f),
                Offset(0.62f, 0.38f)
            )
            starOffsets.forEach { rel ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.18f),
                    radius = 1.4.dp.toPx(),
                    center = Offset(w * rel.x, h * rel.y)
                )
            }
        } else {
            drawRect(color = LightBg)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LightPrimaryContainer.copy(alpha = 0.78f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.05f),
                    radius = w * 1.1f
                )
            )
            val cellSize = 68.dp.toPx()
            val gridStroke = 0.75.dp.toPx()
            val maxGridY = h * 0.45f
            var x = cellSize
            while (x < w) {
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            LightPrimary.copy(alpha = 0.055f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = maxGridY
                    ),
                    start = Offset(x, 0f),
                    end = Offset(x, maxGridY),
                    strokeWidth = gridStroke
                )
                x += cellSize
            }
        }
    }
}

/**
 * Floating frosted pill bottom navigation bar with a centered glowing Royal Blue QR Scanner button,
 * splitting the navigation tabs symmetrically on the left and right.
 */
@Composable
fun FloatingPillBottomBar(
    items: List<FloatingNavDestination>,
    currentRoute: String,
    connectedCount: Int,
    activeCloudSyncCount: Int,
    isDarkTheme: Boolean,
    onSelectRoute: (String) -> Unit,
    onOpenQrScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillGradient = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDarkTheme) 0.80f else 0.88f),
            Color.White.copy(alpha = if (isDarkTheme) 0.66f else 0.74f)
        )
    )
    val pillBorder = Color.White.copy(alpha = if (isDarkTheme) 0.55f else 0.78f)

    val splitIndex = items.size / 2
    val leftItems = items.take(splitIndex)
    val rightItems = items.drop(splitIndex)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .height(70.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Frosted Translucent White Glass Navigation Pill
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = Color.Transparent,
            border = BorderStroke(1.2.dp, pillBorder),
            shadowElevation = 0.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(pillGradient)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                leftItems.forEach { item ->
                    FloatingNavTabItem(
                        item = item,
                        selected = currentRoute == item.route,
                        badgeCount = when (item.route) {
                            ROUTE_RECEIVE -> connectedCount
                            ROUTE_SEND -> activeCloudSyncCount
                            else -> 0
                        },
                        isDarkTheme = isDarkTheme,
                        onClick = { onSelectRoute(item.route) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Reserved center slot for the elevated circular QR scanner button
                Spacer(modifier = Modifier.width(68.dp))

                rightItems.forEach { item ->
                    FloatingNavTabItem(
                        item = item,
                        selected = currentRoute == item.route,
                        badgeCount = when (item.route) {
                            ROUTE_RECEIVE -> connectedCount
                            ROUTE_SEND -> activeCloudSyncCount
                            else -> 0
                        },
                        isDarkTheme = isDarkTheme,
                        onClick = { onSelectRoute(item.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Centered Glowing Royal Blue Circular QR Scanner Button
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(
                width = 2.dp,
                color = if (isDarkTheme) {
                    Color.White.copy(alpha = 0.28f)
                } else {
                    Color.White.copy(alpha = 0.92f)
                }
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(60.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = RoyalBluePrimary,
                    spotColor = RoyalBluePrimary
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF4F8BFF),
                            RoyalBlueVibrant
                        )
                    )
                )
                .clickable(onClick = onOpenQrScanner)
                .minimumInteractiveComponentSize()
                .testTag("floating_scan_qr_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = "Pindai QR Wi-Fi Direct",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingNavTabItem(
    item: FloatingNavDestination,
    selected: Boolean,
    badgeCount: Int,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(item.labelRes)
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            LightPrimary
        } else {
            TextPrimaryLight.copy(alpha = 0.72f)
        },
        label = "nav_icon_tint"
    )
    val pillColor = if (selected) {
        RoyalBlueVibrant.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(pillColor)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(item.testTag)
    ) {
        val iconVector = if (selected) item.selectedIcon else item.unselectedIcon
        if (badgeCount > 0) {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ) {
                        Text(badgeCount.toString())
                    }
                }
            ) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }
        } else {
            Icon(
                imageVector = iconVector,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = iconTint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Sleek circular frosted glass icon button for the transparent TopAppBar.
 */
@Composable
fun FrostedTopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = if (isDarkTheme) Color.White else MaterialTheme.colorScheme.onSurface
) {
    val bgColor = if (isDarkTheme) {
        Color.White.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
    }
    val borderColor = if (isDarkTheme) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Surface(
            shape = CircleShape,
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Translucent frosted icon container designed to make icons crisp and luminous,
 * using semi-transparent black in dark mode for maximum contrast and readability.
 */
@Composable
fun FrostedIconBadge(
    icon: ImageVector,
    contentDescription: String? = null,
    tint: Color = LightPrimary,
    shape: Shape = RoundedCornerShape(12.dp),
    containerSize: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    isHighlighted: Boolean = false,
    highlightBorderColor: Color = LightPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isHighlighted) 1.5.dp else 1.1.dp,
            color = if (isHighlighted) {
                Color(0xFF60A5FA)
            } else {
                Color.White.copy(alpha = 0.25f)
            }
        ),
        shadowElevation = if (isHighlighted) 4.dp else 0.dp,
        modifier = modifier
            .size(containerSize)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = if (isHighlighted) {
                        listOf(
                            Color(0xFF1E293B).copy(alpha = 0.95f),
                            Color(0xFF0F172A).copy(alpha = 0.98f)
                        )
                    } else {
                        listOf(
                            Color.Black.copy(alpha = 0.68f),
                            Color.Black.copy(alpha = 0.52f)
                        )
                    }
                )
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isHighlighted) Color(0xFF60A5FA) else Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

