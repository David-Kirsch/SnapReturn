package com.davidkirsch.snapreturn.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.ui.components.*
import com.davidkirsch.snapreturn.presentation.ui.utils.MerchantUtils
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.HomeViewModel
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.SettingsViewModel
import com.davidkirsch.snapreturn.presentation.utils.BarcodeManager
import com.davidkirsch.snapreturn.presentation.utils.horizontalFadingEdges
import com.davidkirsch.snapreturn.presentation.utils.horizontalScrollbar
import com.davidkirsch.snapreturn.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Composable
fun TrackingHeaderBanner(
    activeTasksCount: Int,
    activeTasksTotalValue: Double,
    warrantiesCount: Int,
    archiveCount: Int,
    selectedTypeFilter: String = "Returns",
    onSelectTypeFilter: (String) -> Unit = {}
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            TealPrimary,
            DarkTeal,
            Color(0xFF0F3A40)
        )
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = DarkTeal,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .background(gradientBrush)
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SMART TRACKING & PROTECTION",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MintAccent,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = CurrencyFormatter.format(activeTasksTotalValue),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Total value in active return window",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.15f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("📊", fontSize = 22.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val returnsSelected = selectedTypeFilter == "Returns"
                    Surface(
                        onClick = { onSelectTypeFilter("Returns") },
                        color = if (returnsSelected) MintAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(
                            if (returnsSelected) 1.5.dp else 1.dp,
                            if (returnsSelected) MintAccent else Color.White.copy(alpha = 0.18f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("⏱️", fontSize = 11.sp)
                            Text(
                                text = "$activeTasksCount Returnables",
                                fontSize = 10.5.sp,
                                fontWeight = if (returnsSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                color = if (returnsSelected) MintAccent else Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    val warrantiesSelected = selectedTypeFilter == "Warranties"
                    Surface(
                        onClick = { onSelectTypeFilter("Warranties") },
                        color = if (warrantiesSelected) MintAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(
                            if (warrantiesSelected) 1.5.dp else 1.dp,
                            if (warrantiesSelected) MintAccent else Color.White.copy(alpha = 0.18f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("🛡️", fontSize = 11.sp)
                            Text(
                                text = "$warrantiesCount Warranties",
                                fontSize = 10.5.sp,
                                fontWeight = if (warrantiesSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                color = if (warrantiesSelected) MintAccent else Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    val archiveSelected = selectedTypeFilter == "Archive"
                    Surface(
                        onClick = { onSelectTypeFilter("Archive") },
                        color = if (archiveSelected) MintAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f),
                        border = BorderStroke(
                            if (archiveSelected) 1.5.dp else 1.dp,
                            if (archiveSelected) MintAccent else Color.White.copy(alpha = 0.18f)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("📦", fontSize = 11.sp)
                            Text(
                                text = "$archiveCount Archive",
                                fontSize = 10.5.sp,
                                fontWeight = if (archiveSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                color = if (archiveSelected) MintAccent else Color.White,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
