package com.englishcoach.ai.billing

import android.app.Activity
import android.content.Context
import android.util.Base64
import android.util.Log
import com.android.billingclient.api.*
import com.englishcoach.ai.BuildConfig
import com.englishcoach.ai.data.prefs.SettingsStore
import com.englishcoach.ai.data.remote.EntitlementRequest
import com.englishcoach.ai.data.remote.LocalAiClient
import com.englishcoach.ai.domain.model.Entitlement
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

data class PremiumOffer(
    val formattedPrice: String,
    val billingPeriod: String,
    val hasFreeTrial: Boolean,
    val details: ProductDetails,
    val offerToken: String,
)

sealed interface BillingEvent {
    data class Message(val text: String) : BillingEvent
    data object PurchaseSuccess : BillingEvent
}

/**
 * Google Play Billing for the single ₹33/month "premium_monthly" auto-renewing
 * subscription (blueprint 13.1). No annual plan. Purchase success is never
 * simulated: premium is granted only for a PURCHASED Play purchase.
 */
class BillingManager(
    private val context: Context,
    private val settings: SettingsStore,
    private val aiClient: LocalAiClient,
    private val scope: CoroutineScope,
) : PurchasesUpdatedListener {

    private val tag = "Billing"
    private val productId = BuildConfig.PREMIUM_PRODUCT_ID

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _offer = MutableStateFlow<PremiumOffer?>(null)
    val offer: StateFlow<PremiumOffer?> = _offer.asStateFlow()

    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    private val _events = MutableSharedFlow<BillingEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<BillingEvent> = _events.asSharedFlow()

    /** Cached entitlement – survives restarts and works offline (with grace period). */
    val entitlement: StateFlow<Entitlement> = settings.entitlement
        .map { e ->
            val stale = e.isPremium && System.currentTimeMillis() - e.checkedAt > OFFLINE_GRACE_MS
            if (stale) e.copy(isPremium = false, state = "unverified") else e
        }
        .stateIn(scope, SharingStarted.Eagerly, Entitlement.FREE)

    val isPremium: StateFlow<Boolean> = entitlement.map { it.isPremium }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private var retryDelay = 1000L

    fun connect() {
        if (client.isReady) { scope.launch { refresh() }; return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _ready.value = true
                    retryDelay = 1000L
                    scope.launch { loadProduct(); refresh() }
                } else {
                    Log.w(tag, "Setup failed: ${result.debugMessage}")
                    _ready.value = false
                }
            }

            override fun onBillingServiceDisconnected() {
                _ready.value = false
                scope.launch {
                    delay(retryDelay)
                    retryDelay = (retryDelay * 2).coerceAtMost(60_000)
                    connect()
                }
            }
        })
    }

    private suspend fun loadProduct() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(productId)
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
            )
        ).build()
        val result = client.queryProductDetails(params)
        val details = result.productDetailsList?.firstOrNull()
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK || details == null) {
            Log.w(tag, "Product not found: ${result.billingResult.debugMessage}")
            return
        }
        // Monthly only: pick the base plan / offer whose recurring phase is P1M.
        val offers = details.subscriptionOfferDetails.orEmpty()
        val monthly = offers.filter { o -> o.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod == "P1M" }
            .ifEmpty { offers }
        val chosen = monthly.firstOrNull { it.offerId != null } ?: monthly.firstOrNull() ?: return
        val recurring = chosen.pricingPhases.pricingPhaseList.last()
        _offer.value = PremiumOffer(
            formattedPrice = recurring.formattedPrice,
            billingPeriod = recurring.billingPeriod,
            hasFreeTrial = chosen.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L },
            details = details,
            offerToken = chosen.offerToken,
        )
    }

    fun launchPurchase(activity: Activity) {
        val offer = _offer.value
        if (!client.isReady || offer == null) {
            _events.tryEmit(BillingEvent.Message("Google Play is not available right now. Check your internet connection and try again."))
            connect()
            return
        }
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(offer.details)
                    .setOfferToken(offer.offerToken)
                    .build()
            )
        ).build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _events.tryEmit(BillingEvent.Message("Could not start purchase (${result.debugMessage.ifBlank { result.responseCode.toString() }})."))
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> scope.launch { purchases.orEmpty().forEach { handlePurchase(it, fromFlow = true) } }
            BillingClient.BillingResponseCode.USER_CANCELED -> _events.tryEmit(BillingEvent.Message("Purchase cancelled."))
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch {
                refresh()
                _events.tryEmit(BillingEvent.Message("You already have Premium. Restored."))
            }
            else -> _events.tryEmit(BillingEvent.Message("Purchase failed: ${result.debugMessage.ifBlank { "error ${result.responseCode}" }}"))
        }
    }

    private suspend fun handlePurchase(purchase: Purchase, fromFlow: Boolean) {
        if (!purchase.products.contains(productId)) return
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                if (!verifySignature(purchase.originalJson, purchase.signature)) {
                    Log.w(tag, "Invalid purchase signature")
                    _events.tryEmit(BillingEvent.Message("Purchase could not be verified."))
                    return
                }
                if (!purchase.isAcknowledged) {
                    val ack = client.acknowledgePurchase(
                        AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                    )
                    if (ack.responseCode != BillingClient.BillingResponseCode.OK) {
                        Log.w(tag, "Acknowledge failed: ${ack.debugMessage}")
                    }
                }
                _pending.value = false
                grant(true, if (purchase.isAutoRenewing) "active" else "cancelled_active", purchase.purchaseToken)
                if (fromFlow) _events.tryEmit(BillingEvent.PurchaseSuccess)
            }
            Purchase.PurchaseState.PENDING -> {
                _pending.value = true
                if (fromFlow) _events.tryEmit(BillingEvent.Message("Payment pending. Premium unlocks once Google Play confirms the payment."))
            }
            else -> Unit
        }
    }

    /** Refresh status from Play (also used for "Restore purchases"). Needs internet. */
    suspend fun refresh(userInitiated: Boolean = false) {
        if (!client.isReady) {
            if (userInitiated) _events.tryEmit(BillingEvent.Message("Connect to the internet to restore purchases."))
            connect()
            return
        }
        val result = client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        )
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            if (userInitiated) _events.tryEmit(BillingEvent.Message("Could not reach Google Play. Try again later."))
            return // keep the cached state
        }
        val mine = result.purchasesList.filter { it.products.contains(productId) }
        val active = mine.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        _pending.value = mine.any { it.purchaseState == Purchase.PurchaseState.PENDING }
        if (active != null) {
            handlePurchase(active, fromFlow = false)
            if (userInitiated) _events.tryEmit(BillingEvent.Message("Premium restored."))
        } else {
            // Expired, cancelled past period end, refunded or revoked.
            grant(false, if (_pending.value) "pending" else "none", null)
            if (userInitiated) _events.tryEmit(BillingEvent.Message("No active Premium subscription found for this Google account."))
        }
    }

    private suspend fun grant(premium: Boolean, state: String, token: String?) {
        settings.saveEntitlement(Entitlement(premium, state, System.currentTimeMillis()))
        // Tell the PC server so it applies the Premium AI allowance (best effort, LAN only).
        runCatching {
            aiClient.reportEntitlement(EntitlementRequest(premium, productId, token, context.packageName))
        }
    }

    private fun verifySignature(json: String, signature: String): Boolean {
        val key = BuildConfig.PLAY_LICENSE_KEY
        if (key.isBlank()) return true // Not configured: rely on Play + optional server verification.
        return try {
            val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(key, Base64.DEFAULT)))
            Signature.getInstance("SHA1withRSA").run {
                initVerify(pub)
                update(json.toByteArray())
                verify(Base64.decode(signature, Base64.DEFAULT))
            }
        } catch (e: Exception) {
            Log.w(tag, "Signature check error", e)
            false
        }
    }

    fun manageSubscriptionUrl(): String =
        "https://play.google.com/store/account/subscriptions?sku=$productId&package=${context.packageName}"

    companion object {
        /** If Play can't be reached, a verified Premium state stays valid for 14 days. */
        const val OFFLINE_GRACE_MS = 14L * 24 * 60 * 60 * 1000
    }
}
