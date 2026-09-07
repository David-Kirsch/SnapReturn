package com.davidkirsch.snapreturn.presentation.ui.screens.auth

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.presentation.ui.viewmodel.EmailAuthViewModel
import com.davidkirsch.snapreturn.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailAuthScreen(
    viewModel: EmailAuthViewModel,
    authState: com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState,
    onBack: () -> Unit,
    onSuccess: () -> Unit,
    onLoginSuccess: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    
    val isLinking = authState is com.davidkirsch.snapreturn.presentation.ui.viewmodel.UserAuthState.Authenticated
    
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSignUp by remember { mutableStateOf(isLinking) } // Default to sign up (link) if already authenticated

    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            onLoginSuccess()
            onSuccess()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        if (isLinking) "Account Settings" 
                        else if (isSignUp) "Create Account" 
                        else "Sign In"
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White,
                    titleContentColor = TextDarkGrey
                )
            )
        },
        containerColor = Color.White
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.White, LightCanvas)
                    )
                )
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (isLinking) "Link Your Account" else if (isSignUp) "Protect Your Receipts" else "Welcome Back",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextDarkGrey,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            
            Text(
                text = if (isLinking) "Add an email and password to log in with either method." 
                       else if (isSignUp) "Create an account to protect your data." 
                       else "Sign in to access your synced receipts.",
                fontSize = 15.sp,
                color = TextMutedGrey,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            // Features section for sign up
            AnimatedVisibility(
                visible = isSignUp && !isLinking,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .background(Color.White, RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "ACCOUNT BENEFITS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = DarkTeal,
                        letterSpacing = 1.sp
                    )
                    
                    AuthFeatureRow(
                        icon = Icons.Default.CloudSync,
                        title = "Real-time Cloud Sync",
                        subtitle = "Your receipts, instantly everywhere."
                    )
                    AuthFeatureRow(
                        icon = Icons.Default.Shield,
                        title = "Data Protection",
                        subtitle = "Encrypted storage for your peace of mind."
                    )
                    AuthFeatureRow(
                        icon = Icons.Default.History,
                        title = "Full History Access",
                        subtitle = "Keep records forever, even on new phones."
                    )
                    AuthFeatureRow(
                        icon = Icons.Default.NotificationsActive,
                        title = "Reliable Alerts",
                        subtitle = "Cloud-powered deadline tracking."
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (passwordVisible) "Hide password" else "Show password"
                        )
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            if (!isSignUp && !isLinking) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = { viewModel.sendPasswordReset(email) },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "Forgot Password?",
                            color = DarkTeal,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (uiState.resetSentMessage != null) {
                Surface(
                    color = DarkTeal.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = DarkTeal,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = uiState.resetSentMessage ?: "",
                            fontSize = 13.sp,
                            color = DarkTeal,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (uiState.error != null) {
                Text(
                    text = uiState.error ?: "",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (uiState.isCollision) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Email already in use",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "This email is already associated with another account (possibly Google). Try signing in with Google instead.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (isSignUp || isLinking) {
                        viewModel.signUp(email, password)
                    } else {
                        viewModel.signIn(email, password)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DarkTeal),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isLoading && email.isNotBlank() && password.isNotBlank()
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                } else {
                    Text(
                        if (isLinking) "Link Email" 
                        else if (isSignUp) "Sign Up" 
                        else "Sign In", 
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!isLinking) {
                TextButton(
                    onClick = { 
                        isSignUp = !isSignUp 
                        viewModel.clearError()
                    }
                ) {
                    Text(
                        text = if (isSignUp) "Already have an account? Sign In" else "Don't have an account? Sign Up",
                        color = DarkTeal
                    )
                }
            }
        }
    }

    val showMergeDialog by viewModel.showMergeDialog.collectAsState()
    val pendingMergeEmail by viewModel.pendingMergeEmail.collectAsState()

    if (showMergeDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.onCancelMerge() },
            title = { Text("Merge Guest Receipts?") },
            text = { 
                Text("You have receipts scanned as a guest. Would you like to merge them into ${pendingMergeEmail ?: "your account"} or keep them separate?") 
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.onConfirmMerge() },
                    colors = ButtonDefaults.buttonColors(containerColor = DarkTeal)
                ) {
                    Text("Merge Receipts")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onKeepSeparate() }) {
                    Text("Keep Separate", color = TextMutedGrey)
                }
            },
            containerColor = Color.White
        )
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MintAccent.copy(alpha = 0.15f),
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = DarkTeal,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Column {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = TextDarkGrey
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = TextMutedGrey
            )
        }
    }
}
