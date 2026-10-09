package com.davidkirsch.snapreturn.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.davidkirsch.snapreturn.domain.model.AssistantMessage
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.AssistantChatUiState
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.AssistantChatViewModel
import com.davidkirsch.snapreturn.ui.theme.AppTextStyles

private val STARTER_QUESTIONS = listOf(
    "Can I still return anything I'm tracking?",
    "How do I file a warranty claim?",
    "What's Best Buy's return policy?",
    "How does Price Drop Protection work?"
)

/**
 * Chat with the SnapReturn Assistant, an AI that answers questions about return
 * policies, warranties, the user's tracked items and how to use the app. There is no
 * human on the other end; see `functions/assistant.js` for how answers are produced.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantChatScreen(
    onNavigateBack: () -> Unit,
    viewModel: AssistantChatViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    var showClearDialog by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<AssistantMessage?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.transientMessage) {
        uiState.transientMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.onNoticeShown()
        }
    }

    // Keep the newest message (or the "thinking" bubble) in view.
    val rowCount = uiState.messages.size + if (uiState.isThinking) 1 else 0
    LaunchedEffect(rowCount) {
        if (rowCount > 0) listState.animateScrollToItem(rowCount - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SnapReturn Assistant") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (uiState.messages.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                    actionIconContentColor = MaterialTheme.colorScheme.primary
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            when {
                uiState.isLoadingHistory && uiState.messages.isEmpty() -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                uiState.messages.isEmpty() && !uiState.isThinking -> {
                    AssistantIntro(
                        enabled = !uiState.dailyLimitReached && uiState.aiNoticeAccepted,
                        onQuestionClick = { viewModel.send(suggestion = it) },
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(uiState.messages, key = { it.id }) { message ->
                            MessageBubble(
                                message = message,
                                onRate = { rating -> viewModel.rate(message, rating) },
                                onReport = { reportTarget = message }
                            )
                        }
                        if (uiState.isThinking) {
                            item(key = "thinking") { ThinkingBubble() }
                        }
                    }
                }
            }

            ChatFooter(
                uiState = uiState,
                onInputChange = viewModel::onInputChange,
                onSend = { viewModel.send() }
            )
        }
    }

    if (!uiState.aiNoticeAccepted) {
        AiDataNoticeDialog(
            onContinue = viewModel::acceptAiNotice,
            onDecline = onNavigateBack
        )
    }

    reportTarget?.let { target ->
        ReportReplyDialog(
            onDismiss = { reportTarget = null },
            onSubmit = { reason, details ->
                reportTarget = null
                viewModel.report(target, reason, details)
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear this chat?") },
            text = { Text("Your conversation with the assistant will be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    viewModel.clearChat()
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AssistantIntro(
    enabled: Boolean,
    onQuestionClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Ask about returns and warranties",
            style = AppTextStyles.ScreenHeader,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "I can check the items you're tracking, look up store return policies and walk you through a warranty claim.",
            style = AppTextStyles.Body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        STARTER_QUESTIONS.forEach { question ->
            OutlinedButton(
                onClick = { onQuestionClick(question) },
                enabled = enabled,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Text(question, style = AppTextStyles.Body, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: AssistantMessage,
    onRate: (AssistantMessage.Rating) -> Unit,
    onReport: () -> Unit
) {
    val isFromUser = message.isFromUser
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isFromUser) Alignment.End else Alignment.Start
    ) {
        if (!isFromUser) AssistantLabel()
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    color = if (isFromUser) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isFromUser) 16.dp else 4.dp,
                        bottomEnd = if (isFromUser) 4.dp else 16.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            SelectionContainer {
                Text(
                    text = message.text,
                    color = if (isFromUser) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = AppTextStyles.Body
                )
            }
        }
        if (!isFromUser) {
            Row(modifier = Modifier.padding(start = 2.dp)) {
                RatingButton(
                    selected = message.rating == AssistantMessage.Rating.UP,
                    selectedIcon = Icons.Filled.ThumbUp,
                    unselectedIcon = Icons.Outlined.ThumbUp,
                    description = "Helpful",
                    onClick = { onRate(AssistantMessage.Rating.UP) }
                )
                RatingButton(
                    selected = message.rating == AssistantMessage.Rating.DOWN,
                    selectedIcon = Icons.Filled.ThumbDown,
                    unselectedIcon = Icons.Outlined.ThumbDown,
                    description = "Not helpful",
                    onClick = { onRate(AssistantMessage.Rating.DOWN) }
                )
                RatingButton(
                    selected = message.reported,
                    selectedIcon = Icons.Filled.Flag,
                    unselectedIcon = Icons.Outlined.Flag,
                    description = if (message.reported) "Reported" else "Report this reply",
                    enabled = !message.reported,
                    onClick = onReport
                )
            }
        }
    }
}

@Composable
private fun RatingButton(
    selected: Boolean,
    selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = description,
            modifier = Modifier.size(16.dp),
            tint = if (selected) MaterialTheme.colorScheme.primary
                   else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
    }
}

/**
 * One-time notice shown before the first question, as required for AI features that send
 * user content to a third-party model. Declining leaves the chat.
 */
@Composable
private fun AiDataNoticeDialog(onContinue: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        },
        title = { Text("Before you start") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Your questions and the items you track are sent to Google's Gemini AI to answer. " +
                        "Don't include sensitive personal information.",
                    style = AppTextStyles.Body
                )
                Text(
                    "The assistant is an AI, not a person, and its answers can be wrong. " +
                        "You can report any reply with the flag icon.",
                    style = AppTextStyles.Body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onContinue) { Text("Continue") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Not now") } }
    )
}

@Composable
private fun ReportReplyDialog(
    onDismiss: () -> Unit,
    onSubmit: (AssistantMessage.ReportReason, String?) -> Unit
) {
    var reason by remember { mutableStateOf<AssistantMessage.ReportReason?>(null) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report this reply") },
        text = {
            Column {
                Text(
                    "Why are you reporting it?",
                    style = AppTextStyles.Body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Column(Modifier.selectableGroup()) {
                    AssistantMessage.ReportReason.entries.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = reason == option,
                                    onClick = { reason = option },
                                    role = Role.RadioButton
                                )
                                .padding(vertical = 2.dp)
                        ) {
                            RadioButton(selected = reason == option, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(option.label, style = AppTextStyles.Body)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= MAX_REPORT_DETAILS) details = it },
                    placeholder = { Text("Add details (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { reason?.let { onSubmit(it, details) } },
                enabled = reason != null
            ) { Text("Report") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private const val MAX_REPORT_DETAILS = 500

@Composable
private fun AssistantLabel() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
    ) {
        Icon(
            Icons.Default.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(4.dp))
        Text("Assistant", style = AppTextStyles.TitleLabel, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ThinkingBubble() {
    Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
        AssistantLabel()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(8.dp))
            Text("Thinking…", style = AppTextStyles.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ChatFooter(
    uiState: AssistantChatUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        when {
            uiState.dailyLimitReached -> {
                val limitText = uiState.dailyLimit?.let { "all $it of today's questions" } ?: "today's questions"
                Text(
                    text = "You've used $limitText. Come back tomorrow, or upgrade your plan for more.",
                    style = AppTextStyles.Body,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                )
            }
            uiState.error != null -> {
                Text(
                    text = uiState.error,
                    color = MaterialTheme.colorScheme.error,
                    style = AppTextStyles.Caption,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = uiState.inputText,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask about a return or warranty…") },
                enabled = !uiState.dailyLimitReached,
                shape = RoundedCornerShape(20.dp),
                maxLines = 5
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = onSend,
                enabled = uiState.canSend,
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = if (uiState.canSend) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(50)
                    )
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
            }
        }

        Text(
            text = "AI answers can be wrong. Check important details with the store.",
            style = AppTextStyles.Caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        )
    }
}
