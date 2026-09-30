package com.davidkirsch.snapreturn.presentation.ui.screens.scan

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.ScanState
import com.davidkirsch.snapreturn.ui.theme.DarkTeal
import kotlinx.coroutines.delay

@Composable
fun ScanProcessingView(scanState: ScanState) {
    val scanMessages = listOf(
        "Extracting items...",
        "Reading receipt details...",
        "Identifying merchant...",
        "Finding purchase date...",
        "Analyzing prices...",
        "Polishing up item details...",
        "Scanning SKU barcodes...",
        "Detecting store location...",
        "Categorizing purchases...",
        "Validating receipt structure...",
        "Matching tax details...",
        "Cross-referencing item names...",
        "Organizing line items...",
        "Clearing scan artifacts..."
    )

    val saveMessages = listOf(
        "Saving selected items...",
        "Uploading to cloud...",
        "Calculating return windows...",
        "Securing your data...",
        "Locking in return countdowns...",
        "Activating warranty passport...",
        "Finalizing tasks...",
        "Syncing with your account...",
        "Writing to secure storage...",
        "Setting up return reminders...",
        "Encrypting local backups...",
        "Verifying cloud sync...",
        "Preparing your dashboard...",
        "Checking expiration alerts..."
    )

    val messages = when (scanState) {
        is ScanState.ProcessingImage,
        is ScanState.ExtractingText,
        is ScanState.ParsingReceipt -> scanMessages
        is ScanState.SavingItems -> saveMessages
        else -> listOf("Processing...")
    }

    var currentMessageIndex by remember(messages) { mutableIntStateOf(0) }

    LaunchedEffect(messages) {
        while (true) {
            delay(3000)
            currentMessageIndex = (currentMessageIndex + 1) % messages.size
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.8f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = DarkTeal,
                strokeWidth = 4.dp
            )

            AnimatedContent(
                targetState = messages[currentMessageIndex],
                transitionSpec = {
                    fadeIn() + slideInVertically { it } togetherWith
                            fadeOut() + slideOutVertically { -it }
                },
                label = "LoadingMessageAnimation"
            ) { text ->
                Text(
                    text = text,
                    style = AppTextStyles.TitleLabel,
                    color = DarkTeal,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
