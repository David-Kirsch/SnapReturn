package com.davidkirsch.snapreturn.presentation.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davidkirsch.snapreturn.ui.theme.DarkTeal
import com.davidkirsch.snapreturn.ui.theme.MintAccent
import com.davidkirsch.snapreturn.ui.theme.TealPrimary

// Same teal -> dark teal -> near-black gradient used by ScanMilestoneOfferDialog / other
// promo surfaces, so this reads as the same "branded moment" family rather than a one-off.
private val SnapReturnTealGradient = Brush.linearGradient(
    listOf(TealPrimary, DarkTeal, Color(0xFF081C1F))
)

/**
 * "Enjoying the app?" bottom sheet, shown to engaged users on a milestone/cooldown basis
 * (see checkRateAppPrompt in HomeScreen, gated by PreferenceManager's rateAppPrompt* fields).
 *
 * Deliberately does NOT wire into Google's official Play In-App Review API -- Google's own
 * docs explicitly prohibit asking a sentiment question ("Do you like the app?") before or
 * while presenting their native rating card. Instead, "Loving it!" here just opens the Play
 * Store listing page directly (an ordinary link, not the special quota-limited API), which is
 * a long-standing, compliant pattern on Android. "Not really" offers the existing bug-report
 * flow and a direct email to the developer instead of a public review, so unhappy users get a
 * real outlet either way, without funneling them toward the Play Store.
 *
 * Visually this borrows the app's teal-gradient promo look (see SnapReturnTealGradient) and
 * the SnapReturnText brand wordmark used in the home top bar -- with snapColor/returnColor
 * overridden to White/MintAccent, since the top bar's normal onSurface/primary colors are
 * tuned for a light surface and would be low-contrast against this dark gradient. Still kept
 * compact -- side-by-side button pairs instead of stacked full-width ones -- so it reads as a
 * quick tap-through, not a full-screen interruption.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RateAppBottomSheet(
    onDismiss: () -> Unit,
    onRateOnPlayStore: () -> Unit,
    onReportBug: () -> Unit,
    onContactDeveloper: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // No built-in drag handle / container fill here -- Material3 draws those as a flat
        // color *above* our content, which would show as a solid-teal strip cutting off the
        // gradient. Instead the content Column below draws its own gradient (and its own
        // drag-handle pill) starting from row zero, so the gradient runs edge-to-edge.
        dragHandle = null,
        containerColor = Color.Transparent
    ) {
        RateAppContent(
            onDismiss = onDismiss,
            onRateOnPlayStore = onRateOnPlayStore,
            onReportBug = onReportBug,
            onContactDeveloper = onContactDeveloper
        )
    }
}

private enum class RateAppStep { ASK, HAPPY, UNHAPPY }

@Composable
private fun RateAppContent(
    onDismiss: () -> Unit,
    onRateOnPlayStore: () -> Unit,
    onReportBug: () -> Unit,
    onContactDeveloper: () -> Unit
) {
    var step by remember { mutableStateOf(RateAppStep.ASK) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SnapReturnTealGradient)
            .navigationBarsPadding()
    ) {
        // Custom drag handle, drawn on top of the gradient instead of relying on
        // ModalBottomSheet's own (which paints on a flat container color above our content).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(width = 32.dp, height = 4.dp)
                    .background(Color.White.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp)
        ) {
        SnapReturnText(
            modifier = Modifier.fillMaxWidth(),
            snapColor = Color.White,
            returnColor = MintAccent,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        when (step) {
            RateAppStep.ASK -> {
                Text(
                    text = "Enjoying it so far? 🙂",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Your feedback helps a ton — I'm building this solo!",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { step = RateAppStep.UNHAPPY },
                        modifier = Modifier.weight(1f).height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Not really", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { step = RateAppStep.HAPPY },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MintAccent,
                            contentColor = Color(0xFF06201F)
                        )
                    ) {
                        Text("Loving it!", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            RateAppStep.HAPPY -> {
                Text(
                    text = "That means a lot! 🎉",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Mind leaving a quick rating? It really helps.",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRateOnPlayStore,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintAccent,
                        contentColor = Color(0xFF06201F)
                    )
                ) {
                    Text("Rate on Play Store", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(36.dp)
                ) {
                    Text(
                        "Maybe later",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.65f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            RateAppStep.UNHAPPY -> {
                Text(
                    text = "Sorry to hear that",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Let me know what's wrong — whichever's easiest:",
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReportBug,
                        modifier = Modifier.weight(1f).height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Icon(
                            Icons.Default.BugReport,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Report Bug", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onContactDeveloper,
                        modifier = Modifier.weight(1f).height(44.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        Icon(
                            Icons.Default.MailOutline,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Contact", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(36.dp)
                ) {
                    Text(
                        "No thanks",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.65f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        }
    }
}
