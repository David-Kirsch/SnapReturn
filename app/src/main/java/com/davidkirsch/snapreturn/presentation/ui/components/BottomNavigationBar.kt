package com.davidkirsch.snapreturn.presentation.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.presentation.ui.screens.NavigationItem
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

class HalfMoonCradleShape(
    private val fabRadiusDp: Dp = 35.dp,
    private val fabCenterYDp: Dp = 3.dp,
    private val gapDp: Dp = 5.dp,
    private val cornerRadiusDp: Dp = 6.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = createCradlePath(size, density)
        return Outline.Generic(path)
    }

    fun createCradlePath(size: Size, density: Density): Path {
        return Path().apply {
            reset()
            val centerX = size.width / 2f
            val r = with(density) { (fabRadiusDp + gapDp).toPx() }
            val cy = with(density) { fabCenterYDp.toPx() }
            val cr = with(density) { cornerRadiusDp.toPx() }

            moveTo(0f, 0f)
            lineTo(centerX - r - cr, 0f)

            quadraticTo(
                centerX - r, 0f,
                centerX - r, cr
            )

            arcTo(
                rect = Rect(
                    left = centerX - r,
                    top = cy - r,
                    right = centerX + r,
                    bottom = cy + r
                ),
                startAngleDegrees = 180f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false
            )

            quadraticTo(
                centerX + r, 0f,
                centerX + r + cr, 0f
            )

            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
    }
}

@Composable
fun BottomNavigationBar(
    hazeState: HazeState,
    selectedItem: NavigationItem? = null,
    onNavigationItemClick: (NavigationItem) -> Unit = {}
) {
    val homeItem = remember { NavigationItem("home", "Home", Icons.Default.Home, "Home") }
    val tasksItem = remember { NavigationItem("tasks", "Tracking", Icons.AutoMirrored.Filled.ReceiptLong, "Tracking") }
    val scanItem = remember { NavigationItem("scan", "Scan", Icons.Default.DocumentScanner, "Scan") }
    val wishlistItem = remember { NavigationItem("wishlist", "Wishlist", Icons.Default.FavoriteBorder, "Wishlist") }
    val settingsItem = remember { NavigationItem("settings", "Settings", Icons.Default.Settings, "Settings") }

    val cradleShape = remember {
        HalfMoonCradleShape(
            fabRadiusDp = 35.dp,
            fabCenterYDp = 3.dp,
            gapDp = 5.dp,
            cornerRadiusDp = 6.dp
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .background(Color.Transparent)
    ) {
        // Dock Bar with high-contrast ambient drop shadow tracing the exact cradle contour
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 32.dp)
                .drawBehind {
                    val density = this
                    val path = cradleShape.createCradlePath(size, density).asAndroidPath()
                    drawIntoCanvas { canvas ->
                        val paint = android.graphics.Paint().apply {
                            color = android.graphics.Color.argb(55, 15, 23, 42) // Dark Slate shadow tone
                            maskFilter = BlurMaskFilter(28f, BlurMaskFilter.Blur.NORMAL) // Strong blur radius
                        }
                        // Casts the shadow upward and outward around the cradle
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.translate(0f, -4f)
                        canvas.nativeCanvas.drawPath(path, paint)
                        canvas.nativeCanvas.restore()
                    }
                }
                .clip(cradleShape)
                .hazeEffect(
                    state = hazeState,
                    // Custom style instead of a HazeMaterials preset: the presets (e.g.
                    // ultraThin) ignore any alpha you pass into containerColor -- they
                    // internally overwrite the tint's alpha with a fixed 0.35f/0.55f, so
                    // tuning transparency requires building our own HazeStyle. Tint alpha is
                    // the main see-through lever (lower = more see-through). Blur radius only
                    // needs to go slightly above the presets' fixed 24.dp -- pushing it too far
                    // (e.g. 48.dp) over-smooths the content into a flat wash that reads as a
                    // more solid/opaque panel, which fights the transparency we're going for.
                    style = run {
                        val surfaceColor = MaterialTheme.colorScheme.surface
                        // Real blur (via RenderEffect) only exists on Android 12+ (API 31).
                        // Below that, Haze falls back to a plain translucent scrim with no
                        // actual blur -- its RenderScript-based blur path for older devices is
                        // experimental/opt-in and noticeably slow (frame lag from background-
                        // thread copying), so we don't enable it. The tint alphas below were
                        // tuned assuming blur is also doing most of the work of obscuring
                        // what's behind the bar; without blur, that same light tint barely
                        // dims anything -- a tester on Android 8-11 saw the nav bar read as
                        // nearly see-through with content fully legible behind it. Below API
                        // 31, use a much heavier tint so the bar still reads as a deliberate
                        // solid-ish panel instead of barely-there glass.
                        val blurSupported = android.os.Build.VERSION.SDK_INT >=
                            android.os.Build.VERSION_CODES.S
                        val tintAlpha = if (blurSupported) {
                            if (surfaceColor.luminance() >= 0.5f) 0.14f else 0.24f
                        } else {
                            if (surfaceColor.luminance() >= 0.5f) 0.82f else 0.88f
                        }
                        HazeStyle(
                            backgroundColor = surfaceColor,
                            tint = HazeTint(surfaceColor.copy(alpha = tintAlpha)),
                            blurRadius = 15.dp,
                            noiseFactor = HazeDefaults.noiseFactor,
                        )
                    }
                )
                .border(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    shape = cradleShape
                )
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = 4.dp, bottom = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(homeItem, selectedItem?.id == "home") {
                    onNavigationItemClick(homeItem)
                }
                BottomNavItem(tasksItem, selectedItem?.id == "tasks") {
                    onNavigationItemClick(tasksItem)
                }

                // Scan label alignment beneath the cutout
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onNavigationItemClick(scanItem) }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        modifier = Modifier.padding(top = 40.dp),
                        text = "Scan",
                        fontSize = 11.sp,
                        fontWeight = if (selectedItem?.id == "scan") FontWeight.Bold else FontWeight.Medium,
                        color = if (selectedItem?.id == "scan") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.2.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                BottomNavItem(wishlistItem, selectedItem?.id == "wishlist") {
                    onNavigationItemClick(wishlistItem)
                }
                BottomNavItem(settingsItem, selectedItem?.id == "settings") {
                    onNavigationItemClick(settingsItem)
                }
            }
        }

        // Floating Center FAB
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 0.dp)
                .size(70.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .border(2.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onNavigationItemClick(scanItem) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.DocumentScanner,
                contentDescription = "Scan",
                modifier = Modifier.size(34.dp),
                tint = if (isSystemInDarkTheme()) Color.Black else Color.White
            )
        }
    }
}

@Composable
fun RowScope.BottomNavItem(
    item: NavigationItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .weight(1f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.contentDescription,
            modifier = Modifier.size(24.dp),
            tint = if (isSelected) activeColor else inactiveColor
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = item.label,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) activeColor else inactiveColor,
            letterSpacing = 0.2.sp
        )
    }
}