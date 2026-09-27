package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.domain.model.PriceDropSavingsEvent
import com.davidkirsch.snapreturn.domain.model.ReceiptItem
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmptyStateViewModel
import com.davidkirsch.snapreturn.presentation.utils.CurrencyFormatter
import com.davidkirsch.snapreturn.presentation.utils.InsightsPdfExporter
import com.davidkirsch.snapreturn.ui.theme.DarkTeal
import com.davidkirsch.snapreturn.ui.theme.MintAccent
import com.davidkirsch.snapreturn.ui.theme.PrimaryEmerald
import com.davidkirsch.snapreturn.ui.theme.TealPrimary
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class InsightsPeriod(val label: String) {
    WEEKLY("Week"),
    MONTHLY("Month"),
    YEARLY("Year"),
    LIFETIME("Lifetime")
}

/**
 * The numbers this screen shows, all bucketed to whichever [InsightsPeriod]
 * the user has selected. Money-kept (returns) and money-missed (expired
 * unreturned) are both computed live from ReceiptItem history, same as the
 * Home tab's FinancialSummaryHero -- money-saved-from-price-drops is the one
 * stat that can't be computed live (see PriceDropSavingsEvent's doc comment)
 * and instead reads from the logged event ledger.
 */
private data class InsightsStats(
    val totalSpent: Double,
    val itemCount: Int,
    val avgOrderValue: Double,
    val spentItems: List<ReceiptItem>,
    val recoveredByReturning: Double,
    val returnedCount: Int,
    val returnedItems: List<ReceiptItem>,
    val missedValue: Double,
    val missedCount: Int,
    val missedItems: List<ReceiptItem>,
    val returnRatePercent: Int?,
    val priceDropSavings: Double,
    val priceDropCount: Int,
    val priceDropEvents: List<PriceDropSavingsEvent>,
    val categorySpend: List<Pair<String, Double>>
)

/**
 * Which stat tile the user tapped, if any -- drives which history list the
 * detail sheet at the bottom of InsightsScreen shows. Kept private/simple
 * since Return Rate has no list of its own (it's a ratio of the other two).
 */
private enum class InsightsDetailKind(val title: String) {
    SPENT("All Purchases"),
    RETURNED("Returned Items"),
    MISSED("Missed / Expired Items"),
    PRICE_DROPS("Price Drop History")
}

private fun periodStart(period: InsightsPeriod, today: LocalDate): LocalDate? = when (period) {
    InsightsPeriod.WEEKLY -> today.with(DayOfWeek.MONDAY)
    InsightsPeriod.MONTHLY -> today.withDayOfMonth(1)
    InsightsPeriod.YEARLY -> today.withDayOfYear(1)
    InsightsPeriod.LIFETIME -> null
}

private fun computeInsightsStats(
    tasks: List<ReceiptItem>,
    savingsEvents: List<PriceDropSavingsEvent>,
    period: InsightsPeriod,
    today: LocalDate
): InsightsStats {
    val start = periodStart(period, today)
    val startMillis = start?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()

    fun LocalDate?.inPeriod() = this != null && (start == null || !this.isBefore(start))
    fun Long?.inPeriod() = this != null && (startMillis == null || this >= startMillis)

    val spentItems = tasks.filter { it.purchaseDate.inPeriod() }
    val totalSpent = spentItems.sumOf { it.totalPrice }

    val returnedInPeriod = tasks.filter { it.isReturned && it.returnedAt.inPeriod() }
    val recoveredByReturning = returnedInPeriod.sumOf { it.totalPrice }

    // "Missed" = the return window closed without the item being returned --
    // money that's no longer recoverable. Bucketed by when the window closed,
    // since that's the moment the loss became final.
    val missedInPeriod = tasks.filter {
        !it.isReturned && it.returnDeadlineDate != null && it.returnDeadlineDate!!.isBefore(today) &&
            it.returnDeadlineDate.inPeriod()
    }
    val missedValue = missedInPeriod.sumOf { it.totalPrice }

    val decidedCount = returnedInPeriod.size + missedInPeriod.size
    val returnRatePercent = if (decidedCount > 0) {
        ((returnedInPeriod.size.toDouble() / decidedCount) * 100).toInt()
    } else null

    val eventsInPeriod = savingsEvents.filter { it.detectedAt.inPeriod() }
    val priceDropSavings = eventsInPeriod.sumOf { it.amountSaved }

    val categorySpend = spentItems
        .groupBy { it.category.ifBlank { "Other" } }
        .map { (category, items) -> category to items.sumOf { it.totalPrice } }
        .filter { it.second > 0.0 }
        .sortedByDescending { it.second }

    return InsightsStats(
        totalSpent = totalSpent,
        itemCount = spentItems.size,
        avgOrderValue = if (spentItems.isNotEmpty()) totalSpent / spentItems.size else 0.0,
        spentItems = spentItems.sortedByDescending { it.purchaseDate },
        recoveredByReturning = recoveredByReturning,
        returnedCount = returnedInPeriod.size,
        returnedItems = returnedInPeriod.sortedByDescending { it.returnedAt ?: 0L },
        missedValue = missedValue,
        missedCount = missedInPeriod.size,
        missedItems = missedInPeriod.sortedByDescending { it.returnDeadlineDate },
        returnRatePercent = returnRatePercent,
        priceDropSavings = priceDropSavings,
        priceDropCount = eventsInPeriod.size,
        priceDropEvents = eventsInPeriod.sortedByDescending { it.detectedAt },
        categorySpend = categorySpend
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    onNavigateBack: () -> Unit,
    viewModel: EmptyStateViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val tasks by viewModel.tasks.collectAsState()
    val savingsEvents by viewModel.priceDropSavingsEvents.collectAsState()

    var period by rememberSaveable { mutableStateOf(InsightsPeriod.MONTHLY) }
    var isExporting by remember { mutableStateOf(false) }

    val today = remember { LocalDate.now() }
    val stats = remember(tasks, savingsEvents, period, today) {
        computeInsightsStats(tasks, savingsEvents, period, today)
    }
    // Currency follows whatever the user's items are actually priced in --
    // falls back to USD only when there's genuinely nothing tracked yet.
    val currency = remember(tasks) { tasks.firstOrNull()?.currency ?: "USD" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Insights", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                PeriodSelectorRow(selected = period, onSelect = { period = it })
            }

            item {
                InsightsHeroStat(
                    label = "TOTAL SPENT",
                    value = CurrencyFormatter.format(stats.totalSpent, currency),
                    subtitle = if (stats.itemCount > 0) {
                        "${stats.itemCount} item${if (stats.itemCount == 1) "" else "s"} · avg ${CurrencyFormatter.format(stats.avgOrderValue, currency)}"
                    } else {
                        "No purchases tracked ${periodDescriptor(period)}"
                    }
                )
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    InsightsStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.CheckCircle,
                        iconTint = PrimaryEmerald,
                        label = "Kept by Returning",
                        value = CurrencyFormatter.format(stats.recoveredByReturning, currency),
                        caption = "${stats.returnedCount} returned"
                    )
                    InsightsStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.TrendingDown,
                        iconTint = Color(0xFF7C3AED),
                        label = "From Price Drops",
                        value = CurrencyFormatter.format(stats.priceDropSavings, currency),
                        caption = "${stats.priceDropCount} drop${if (stats.priceDropCount == 1) "" else "s"} found"
                    )
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    InsightsStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.HourglassDisabled,
                        iconTint = Color(0xFFE11D48),
                        label = "Missed (Expired)",
                        value = CurrencyFormatter.format(stats.missedValue, currency),
                        caption = "${stats.missedCount} window${if (stats.missedCount == 1) "" else "s"} closed"
                    )
                    InsightsStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Insights,
                        iconTint = TealPrimary,
                        label = "Return Rate",
                        value = stats.returnRatePercent?.let { "$it%" } ?: "—",
                        caption = if (stats.returnRatePercent != null) "of decided items" else "No decisions yet"
                    )
                }
            }

            if (stats.categorySpend.isNotEmpty()) {
                item {
                    Text(
                        "SPEND BY CATEGORY",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                item {
                    CategoryBreakdownCard(categorySpend = stats.categorySpend, currency = currency)
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        if (isExporting) return@OutlinedButton
                        isExporting = true
                        coroutineScope.launch {
                            try {
                                InsightsPdfExporter.exportAndShare(context, tasks)
                            } catch (e: Exception) {
                                android.util.Log.e("InsightsScreen", "PDF export failed", e)
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting && tasks.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Preparing PDF…", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    } else {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export Full History (PDF)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Every item you've ever tracked, with purchase date, price, and return status.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

private fun periodDescriptor(period: InsightsPeriod): String = when (period) {
    InsightsPeriod.WEEKLY -> "this week"
    InsightsPeriod.MONTHLY -> "this month"
    InsightsPeriod.YEARLY -> "this year"
    InsightsPeriod.LIFETIME -> "yet"
}

@Composable
private fun PeriodSelectorRow(selected: InsightsPeriod, onSelect: (InsightsPeriod) -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(4.dp)) {
            InsightsPeriod.values().forEach { option ->
                val isSelected = option == selected
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(option) }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                        Text(
                            option.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightsHeroStat(label: String, value: String, subtitle: String) {
    val gradientBrush = androidx.compose.ui.graphics.Brush.linearGradient(
        colors = listOf(TealPrimary, DarkTeal, Color(0xFF0F3A40))
    )
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkTeal,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradientBrush)
                .padding(20.dp)
        ) {
            Column {
                Text(
                    label,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    value,
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    subtitle,
                    color = MintAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun InsightsStatCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    caption: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Surface(
                shape = CircleShape,
                color = iconTint.copy(alpha = 0.12f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                value,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                caption,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryBreakdownCard(categorySpend: List<Pair<String, Double>>, currency: String) {
    val maxValue = categorySpend.maxOf { it.second }
    val topCategories = categorySpend.take(8)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            topCategories.forEach { (category, amount) ->
                val fraction = if (maxValue > 0) (amount / maxValue).toFloat().coerceIn(0.04f, 1f) else 0.04f
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            category,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            CurrencyFormatter.format(amount, currency),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .background(TealPrimary, RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}
