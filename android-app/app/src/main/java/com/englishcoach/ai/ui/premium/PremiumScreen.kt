package com.englishcoach.ai.ui.premium

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.englishcoach.ai.billing.BillingEvent
import com.englishcoach.ai.domain.model.AccessPolicy
import com.englishcoach.ai.navigation.LocalContainer
import com.englishcoach.ai.ui.components.*
import com.englishcoach.ai.ui.theme.*
import kotlinx.coroutines.launch

/** Screen 16 – ₹33/month Premium through Google Play Billing. Never simulates success. */
@Composable
fun PremiumScreen(nav: NavHostController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val premium by c.billing.isPremium.collectAsStateWithLifecycle()
    val entitlement by c.billing.entitlement.collectAsStateWithLifecycle()
    val offer by c.billing.offer.collectAsStateWithLifecycle()
    val ready by c.billing.ready.collectAsStateWithLifecycle()
    val pending by c.billing.pending.collectAsStateWithLifecycle()
    val internet by c.connection.internet.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var restoring by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        c.billing.connect()
        c.billing.events.collect { e ->
            when (e) {
                is BillingEvent.Message -> snackbar.showSnackbar(e.text)
                BillingEvent.PurchaseSuccess -> snackbar.showSnackbar("Welcome to Premium! Ads are removed and everything is unlocked.")
            }
        }
    }

    val price = offer?.formattedPrice ?: "₹33"

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = { AppTopBar("Premium", onBack = { nav.popBackStack() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(DeepBlue, BrightBlue))).padding(20.dp)) {
                Column {
                    Icon(Icons.Default.WorkspacePremium, null, tint = PremiumGold, modifier = Modifier.size(40.dp))
                    Text("English Coach Premium", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("$price / month", color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text("Monthly plan only · cancel anytime", color = Color.White.copy(alpha = 0.85f))
                }
            }

            if (premium) {
                SectionCard {
                    StatusChip("Premium active", Success, Icons.Default.CheckCircle)
                    Spacer(Modifier.height(6.dp))
                    Text(if (entitlement.state == "cancelled_active") "Your subscription is cancelled and stays active until the end of the paid period."
                        else "Thank you for supporting English Coach AI.")
                    TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.billing.manageSubscriptionUrl()))) }) {
                        Text("Manage or cancel in Google Play")
                    }
                }
            }

            SectionCard {
                Text("What you get", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Benefit("All 12 categories (free: 3 starter categories)")
                Benefit("Beginner, Intermediate and Advanced levels")
                Benefit("Full 30-day and 45-day plans (free: 7-day preview)")
                Benefit("${AccessPolicy.PREMIUM_AI_MINUTES} AI speaking minutes a day (free: ${AccessPolicy.FREE_AI_MINUTES})")
                Benefit("Full grammar and vocabulary library")
                Benefit("Detailed word-level pronunciation feedback")
                Benefit("All offline course downloads")
                Benefit("No ads")
            }

            if (pending) StatusChip("Payment pending – Premium unlocks once Google Play confirms it", Warning, Icons.Default.HourglassTop)
            if (!internet) StatusChip("No internet – purchases and restore need a connection", Warning, Icons.Default.CloudOff)

            if (!premium) {
                PrimaryButton(
                    when {
                        !internet -> "Connect to the internet to subscribe"
                        !ready || offer == null -> "Connecting to Google Play…"
                        else -> "Subscribe for $price/month"
                    },
                    enabled = internet && ready && offer != null && activity != null && !pending,
                    icon = Icons.Default.WorkspacePremium,
                ) { c.billing.launchPurchase(activity!!) }
                if (internet && ready && offer == null) {
                    Text("The Premium plan isn't available from Google Play yet. If you installed the app outside Google Play, install it from the Play Store to subscribe.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OutlinedButton(
                onClick = { scope.launch { restoring = true; c.billing.refresh(userInitiated = true); restoring = false } },
                enabled = !restoring, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (restoring) "Checking…" else "Restore purchases") }

            Text(
                "Subscription renews automatically every month at $price (price set in Google Play and may include taxes) until you cancel. " +
                    "Payment is charged to your Google Play account when you confirm. Cancel anytime in Google Play → Payments & subscriptions → Subscriptions at least 24 hours before renewal; " +
                    "Premium remains active until the end of the current billing period. There is no annual plan.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Benefit(text: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.CheckCircle, null, tint = Success, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}
