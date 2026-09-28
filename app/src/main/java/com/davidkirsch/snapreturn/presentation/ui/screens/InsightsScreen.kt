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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
 * Which stat tile the user tapped, if any -- drives which history list (and which
 * plain-language description) the detail sheet at the bottom of InsightsScreen shows.
 * RETURN_RATE has no history list of its own (it's a ratio of RETURNED and MISSED), so
 * its sheet shows just the description plus a small breakdown instead.
 */
private enum class InsightsDetailKind(val title: String) {
    SPENT("All Purchases"),
    RETURNED("Returned Items"),
    MISSED("Missed / Expired Items"),
    PRICE_DROPS("Price Drop History"),
    RETURN_RATE("Return Rate")
}

private fun periodStart(period: InsightsPeriod, today: LocalDate): LocalDate? = when (period) {
    InsightsPeriod.WEEKLY -> today.with(DayOfWeek.MONDAY)
    InsightsPeriod.MONTHLY -> today.withDayOfMonth(1)
    InsightsPeriod.YEARLY -> today.withDayOfYear(1)
    InsightsPeriod.LIFETIME -> null
}

// For a returned item, `category` is overwritten to the literal "Returned Items"
// marker at return time, so grouping/display by it directly would show that marker
// as if it were a real category. `originalCategory` preserves the real pre-return
// category -- mirrors the restore pattern used in TaskDetailViewCard.kt.
private fun ReceiptItem.displayCategory(): String {
    return if (category == "Returned Items") {
        originalCategory?.takeIf { it.isNotBlank() && it != "Returned Items" } ?: "Other"
    } else {
        category.ifBlank { "Other" }
    }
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

    // Collapse near-duplicate events before bucketing by period -- see
    // dedupePriceDropEvents' doc comment for why this only drops events whose item
    // is no longer live, and never touches events for two genuinely separate items.
    val liveItemIds = tasks.mapNotNull { it.id.toLongOrNull() }.toSet()
    val dedupedSavingsEvents = dedupePriceDropEvents(savingsEvents, liveItemIds)
    val eventsInPeriod = dedupedSavingsEvents.filter { it.detectedAt.inPeriod() }
    val priceDropSavings = eventsInPeriod.sumOf { it.amountSaved }

    val categorySpend = spentItems
        .groupBy { it.displayCategory() }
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

// How close two events for the same merchant + before/after price need to be in time
// to be treated as the stale/live pair of one rematch-duplicated item, rather than two
// independent occurrences of the same drop months apart.
private const val DUPLICATE_PRICE_DROP_EVENT_WINDOW_MS = 48L * 60 * 60 * 1000

/**
 * Collapses price-drop events that almost certainly describe the same real-world drop
 * logged twice because the underlying receipt item got duplicated or re-matched under a
 * new itemId (see SyncManager.maybeLogPriceDropSavings' doc comment).
 *
 * This can NOT be told apart from a user genuinely owning two of the same product (two
 * separate line items, same merchant, same price) by merchant+price alone -- both cases
 * look identical from the event data. The distinguishing signal is whether the item
 * behind an event still exists: a rematch leaves its old item orphaned (deleted/replaced),
 * while two genuine purchases both still have live items today. So within a group of
 * events that share a merchant and before/after price, an orphaned event is only dropped
 * when a *live* event in that same group is close enough in time to be its replacement;
 * live events are never dropped, and a group where every item is now gone is left alone
 * entirely, since there's no way to tell a stale duplicate from real history at that point.
 */
private fun dedupePriceDropEvents(
    events: List<PriceDropSavingsEvent>,
    liveItemIds: Set<Long>
): List<PriceDropSavingsEvent> {
    if (events.size <= 1) return events
    return events
        .groupBy { "${it.merchantName.trim().lowercase()}|${it.originalPrice}|${it.newPrice}" }
        .values
        .flatMap { group ->
            if (group.size <= 1) return@flatMap group
            val live = group.filter { it.itemId in liveItemIds }
            if (live.isEmpty()) {
                group
            } else {
                val orphaned = group - live.toSet()
                val keptOrphaned = orphaned.filter { orphanedEvent ->
                    live.none { liveEvent ->
                        kotlin.math.abs(orphanedEvent.detectedAt - liveEvent.detectedAt) <= DUPLICATE_PRICE_DROP_EVENT_WINDOW_MS
                    }
                }
                live + keptOrphaned
            }
        }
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
    var selectedDetail by remember { mutableStateOf<InsightsDetailKind?>(null) }
    val detailSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                    },
                    onClick = { selectedDetail = InsightsDetailKind.SPENT }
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
                        caption = "${stats.returnedCount} returned",
                        onClick = { selectedDetail = InsightsDetailKind.RETURNED }
                    )
                    InsightsStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.TrendingDown,
                        iconTint = Color(0xFF7C3AED),
                        label = "From Price Drops",
                        value = CurrencyFormatter.format(stats.priceDropSavings, currency),
                        caption = "${stats.priceDropCount} drop${if (stats.priceDropCount == 1) "" else "s"} found",
                        onClick = { selectedDetail = InsightsDetailKind.PRICE_DROPS }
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
                        caption = "${stats.missedCount} window${if (stats.missedCount == 1) "" else "s"} closed",
                        onClick = { selectedDetail = InsightsDetailKind.MISSED }
                    )
                    InsightsStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.Insights,
                        iconTint = TealPrimary,
                        label = "Return Rate",
                        value = stats.returnRatePercent?.let { "$it%" } ?: "—",
                        caption = if (stats.returnRatePercent != null) "of decided items" else "No decisions yet",
                        onClick = { selectedDetail = InsightsDetailKind.RETURN_RATE }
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

    val detailKind = selectedDetail
    if (detailKind != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedDetail = null },
            sheetState = detailSheetState,
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            InsightsDetailSheetContent(kind = detailKind, stats = stats, currency = currency, period = period)
        }
    }
}

@Composable
private fun InsightsDetailSheetContent(
    kind: InsightsDetailKind,
    stats: InsightsStats,
    currency: String,
    period: InsightsPeriod
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .padding(horizontal = 20.dp)
    ) {
        Text(
            kind.title,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        // Plain-language explanation of what this tile's number actually means --
        // added because "Kept by Returning" / "From Price Drops" / etc. read as
        // unclear shorthand on first use without it.
        Text(
            detailDescription(kind, stats, period),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))

        when (kind) {
            InsightsDetailKind.PRICE_DROPS -> {
                if (stats.priceDropEvents.isEmpty()) {
                    InsightsDetailEmptyState("No price drops found for this period.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(stats.priceDropEvents) { event ->
                            PriceDropHistoryRow(event = event)
                        }
                    }
                }
            }
            InsightsDetailKind.RETURNED -> {
                if (stats.returnedItems.isEmpty()) {
                    InsightsDetailEmptyState("No returned items for this period.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(stats.returnedItems) { item ->
                            InsightsItemHistoryRow(
                                itemName = item.itemName,
                                merchantName = item.merchantName,
                                dateLabel = item.returnedAt?.let {
                                    java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                                        .format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
                                } ?: "Unknown date",
                                trailingValue = CurrencyFormatter.format(item.totalPrice, currency),
                                trailingLabel = "kept"
                            )
                        }
                    }
                }
            }
            InsightsDetailKind.MISSED -> {
                if (stats.missedItems.isEmpty()) {
                    InsightsDetailEmptyState("No missed return windows for this period.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(stats.missedItems) { item ->
                            InsightsItemHistoryRow(
                                itemName = item.itemName,
                                merchantName = item.merchantName,
                                dateLabel = item.returnDeadlineDate?.format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
                                    ?: "Unknown date",
                                trailingValue = CurrencyFormatter.format(item.totalPrice, currency),
                                trailingLabel = "missed"
                            )
                        }
                    }
                }
            }
            InsightsDetailKind.SPENT -> {
                if (stats.spentItems.isEmpty()) {
                    InsightsDetailEmptyState("No purchases tracked for this period.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(stats.spentItems) { item ->
                            InsightsItemHistoryRow(
                                itemName = item.itemName,
                                merchantName = item.merchantName,
                                dateLabel = item.purchaseDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                                trailingValue = CurrencyFormatter.format(item.totalPrice, currency),
                                trailingLabel = "spent"
                            )
                        }
                    }
                }
            }
            InsightsDetailKind.RETURN_RATE -> {
                // No history list of its own -- it's a ratio of RETURNED and MISSED, so
                // show that breakdown directly instead of an empty-looking sheet.
                val decidedCount = stats.returnedCount + stats.missedCount
                if (decidedCount == 0) {
                    InsightsDetailEmptyState("No returned or expired items to calculate a rate from yet.")
                } else {
                    Column(
                        modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReturnRateBreakdownRow(
                            label = "Returned",
                            count = stats.returnedCount,
                            iconTint = PrimaryEmerald
                        )
                        ReturnRateBreakdownRow(
                            label = "Missed (expired)",
                            count = stats.missedCount,
                            iconTint = Color(0xFFE11D48)
                        )
                    }
                }
            }
        }
    }
}

// "this week" / "this month" / "this year" / "overall" -- phrasing for a description
// sentence like "...items you returned this month". Deliberately separate from
// periodDescriptor() above, whose LIFETIME case ("yet") only reads correctly at the end
// of "No purchases tracked yet", not mid-sentence here.
private fun periodDescriptionPhrase(period: InsightsPeriod): String = when (period) {
    InsightsPeriod.WEEKLY -> "this week"
    InsightsPeriod.MONTHLY -> "this month"
    InsightsPeriod.YEARLY -> "this year"
    InsightsPeriod.LIFETIME -> "overall"
}

// One plain-language sentence per tile, shown at the top of its detail sheet, explaining
// what the number on the tile actually represents -- e.g. "Kept by Returning" alone
// doesn't make clear it's money recovered by returning items, not items kept.
private fun detailDescription(kind: InsightsDetailKind, stats: InsightsStats, period: InsightsPeriod): String {
    val whenPhrase = periodDescriptionPhrase(period)
    return when (kind) {
        InsightsDetailKind.SPENT ->
            "Every purchase you're tracking $whenPhrase — ${stats.itemCount} item${if (stats.itemCount == 1) "" else "s"} — whether you kept it or returned it."
        InsightsDetailKind.RETURNED ->
            "The amount you recouped by returning ${stats.returnedCount} item${if (stats.returnedCount == 1) "" else "s"} $whenPhrase."
        InsightsDetailKind.PRICE_DROPS ->
            "How much you saved when ${stats.priceDropCount} tracked item${if (stats.priceDropCount == 1) "" else "s"} dropped in price after you bought ${if (stats.priceDropCount == 1) "it" else "them"} — the gap between what you paid and the lower price we found."
        InsightsDetailKind.MISSED ->
            "The value of ${stats.missedCount} item${if (stats.missedCount == 1) "" else "s"} whose return window closed $whenPhrase before you returned ${if (stats.missedCount == 1) "it" else "them"} — money that's no longer recoverable."
        InsightsDetailKind.RETURN_RATE -> {
            val decidedCount = stats.returnedCount + stats.missedCount
            "Of the $decidedCount item${if (decidedCount == 1) "" else "s"} you've decided on $whenPhrase — returned, or kept past the deadline — the share you actually returned."
        }
    }
}

@Composable
private fun ReturnRateBreakdownRow(label: String, count: Int, iconTint: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(iconTint, shape = CircleShape)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            "$count item${if (count == 1) "" else "s"}",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InsightsDetailEmptyState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            message,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun PriceDropHistoryRow(event: PriceDropSavingsEvent) {
    val dateLabel = remember(event.detectedAt) {
        java.time.Instant.ofEpochMilli(event.detectedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            .format(DateTimeFormatter.ofPattern("MMM dd, yyyy"))
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    event.itemName,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "${event.merchantName} · $dateLabel",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        CurrencyFormatter.format(event.originalPrice, event.currency),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        CurrencyFormatter.format(event.newPrice, event.currency),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7C3AED)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                "-${CurrencyFormatter.format(event.amountSaved, event.currency)}",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF7C3AED)
            )
        }
    }
}

@Composable
private fun InsightsItemHistoryRow(
    itemName: String,
    merchantName: String,
    dateLabel: String,
    trailingValue: String,
    trailingLabel: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    itemName,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "$merchantName · $dateLabel",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    trailingValue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    trailingLabel,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun InsightsHeroStat(label: String, value: String, subtitle: String, onClick: (() -> Unit)? = null) {
    val gradientBrush = androidx.compose.ui.graphics.Brush.linearGradient(
        colors = listOf(TealPrimary, DarkTeal, Color(0xFF0F3A40))
    )
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DarkTeal,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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
                    fontSize = 30.sp,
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
    caption: String,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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
