package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpFAQScreen(
    onNavigateBack: () -> Unit,
    onNavigateToReportIssue: () -> Unit = {},
    // Null hides the assistant button (the remote kill switch is off).
    onNavigateToAssistant: (() -> Unit)? = null,
    onReplayOnboarding: () -> Unit = {}
) {
    val faqItems = remember {
        listOf(
            FAQItem(
                question = "How do I delete an item?",
                answer = "To delete an item, you can swipe left on the item in your list on the Tracking tab."
            ),
            FAQItem(
                question = "How do I edit an item's details?",
                answer = "To edit an item, you can swipe right on the item in your list on the Tracking tab. You can then modify the item name, price, or return deadline."
            ),
            FAQItem(
                question = "How do I view warranty information?",
                answer = "If an item has warranty coverage, it will show a 'Shield' icon in the list. Tap the item to open its details. If AI detected a warranty, you'll see a 'Warranty & Protection' section with details on coverage, claim steps, and provider info."
            ),
            FAQItem(
                question = "How do reminders work?",
                answer = "Reminders are designed to ensure you never miss a return window. You can enable them in Settings -> Reminders. You can choose to be notified daily between 3 and 14 days before the return window closes. The app will send you a push notification at your preferred time."
            ),
            FAQItem(
                question = "What is the 'Sync Now' feature?",
                answer = "This feature automatically adds your return deadlines as events in your personal phone calendar (Google Calendar, etc.). This gives you an extra layer of visibility across your devices."
            ),
            FAQItem(
                question = "Is my data backed up?",
                answer = "If you sign in with Google Sign-In or Email/Password, your receipts and items are securely backed up to the cloud. If you use Guest Mode, your data is only saved locally on your device and will be lost if you uninstall or clear the storage the app."
            ),
            FAQItem(
                question = "What's the difference between Free and Pro?",
                answer = "Free lets you track up to 10 active items at a time, with return reminders, calendar sync and the Warranty Passport. Items beyond that are 'Locked' until you upgrade. SnapReturn Pro lets you track up to 50 items and adds Price Drop Protection, Wishlist price tracking, your full archive of returned and expired items, more AI assistant questions, and no ads."
            ),
            FAQItem(
                question = "Why can't SnapReturn find my item for price tracking?",
                answer = "Receipts often shorten product names, and some stores only show prices for " +
                    "a specific area. To help: add your ZIP code in Settings -> Shopping Region & " +
                    "Currency so we check stores near you. Then open the item and tap Search, scan " +
                    "the barcode on the product or its box, or use a link to the product from the " +
                    "store's website or app (you can also share a link to SnapReturn from your " +
                    "browser). If we suggested the wrong product, tap 'Not it' and pick the right one."
            ),
            FAQItem(
                question = "What if I accidentally clicked on 'Mark as Returned' in the Details screen?",
                answer = "You can view your items that were returned or past the return window in the Tracking tab when you select the Archive chip. Once you click on that item and are viewing the Detail screen, you can scroll to the bottom of the card and tap 'Revert to Active' "
            ),
            FAQItem(
                question = "Can I view my money recovered by year or month?",
                answer = "Yes! Tapping on the Total Money Recovered column in the Home screen will cycle through Yearly and Monthly Money Recovered as well."
            ),
            FAQItem(
                question = "Have a feature request?",
                answer = "We would love to hear your ideas and suggestions! You can submit feature requests directly through the Report an Issue tab.",
                actionText = "Open Report an Issue",
                onActionClick = onNavigateToReportIssue
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Help & FAQ") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 32.dp)
        ) {
            item {
                Text(
                    text = "Common Questions",
                    style = AppTextStyles.TitleLabel,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            
            items(faqItems) { item ->
                FAQExpandableCard(item)
            }
            
            item {
                Spacer(modifier = Modifier.height(24.dp))
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            "Still need help?",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            if (onNavigateToAssistant != null) {
                                "Ask the SnapReturn Assistant about your items, a store's return policy or a warranty claim. To report a bug, use Report an Issue."
                            } else {
                                "To report a bug or suggest a feature, use Report an Issue."
                            },
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        if (onNavigateToAssistant != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onNavigateToAssistant,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Ask the Assistant", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            "Want to replay the onboarding tour?",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Review feature walkthroughs anytime.",
                            style = AppTextStyles.Caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )
                        Button(
                            onClick = onReplayOnboarding,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Replay Onboarding Tour", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

data class FAQItem(
    val question: String,
    val answer: String,
    val actionText: String? = null,
    val onActionClick: (() -> Unit)? = null
)

@Composable
fun FAQExpandableCard(item: FAQItem) {
    var expanded by remember { mutableStateOf(false) }
    val rotationState by animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "rotation")

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = item.question,
                    style = AppTextStyles.TitleLabel,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.rotate(rotationState),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            
            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = item.answer,
                        style = AppTextStyles.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )
                    if (item.actionText != null && item.onActionClick != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = item.onActionClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(item.actionText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
