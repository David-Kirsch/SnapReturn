package com.receipt2task.app.presentation.ui.screens.scan

import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.receipt2task.app.presentation.ui.viewmodel.ScanState

@Composable
fun ScanProcessingView(scanState: ScanState) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .padding(bottom = 100.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = Color(0xFFFF4E00),
                strokeWidth = 4.dp
            )

            Text(
                text = when (scanState) {
                    is ScanState.ProcessingImage -> "Processing image..."
                    is ScanState.ExtractingText -> "Extracting items..."
                    is ScanState.ParsingReceipt -> "Parsing receipt..."
                    is ScanState.SavingItems -> "Saving selected items..."
                    else -> "Processing..."
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }
    }
}
