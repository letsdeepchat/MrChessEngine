package com.mrchess.app.premium

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.mrchess.core.premium.Tier
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Google Play Billing, the only shop of the app. Prices come from Play as formatted text; purchases are
 * acknowledged (Play refunds them after three days otherwise) and read back from Play at every launch
 * and return to the app, so a cancelled or refunded plan ends by itself. Nothing is sent anywhere else.
 */
class PlayBilling(private val context: Context, private val prefs: SharedPreferences, private val scope: CoroutineScope) : EntitlementRepository {
    private val _tier = MutableStateFlow(Tier.byId(prefs.getString(KEY_TIER, null)))
    override val tier: StateFlow<Tier> = _tier
    private val _shop = MutableStateFlow(ShopState())
    override val shop: StateFlow<ShopState> = _shop
    private val _messages = Channel<String>(Channel.BUFFERED)
    override val messages = _messages.receiveAsFlow()

    private var details: Map<Tier, ProductDetails> = emptyMap()
    private var owned: List<Purchase> = emptyList()
    private val lock = Mutex()

    private val client: BillingClient by lazy {
        BillingClient.newBuilder(context)
            .setListener { result, purchases -> onPurchases(result, purchases.orEmpty()) }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
    }

    override fun refresh() { scope.launch { sync() } }

    override suspend fun restore(): String {
        val ok = sync()
        return when {
            !ok -> _shop.value.problem ?: NOT_REACHED
            _tier.value.paid -> "Restored: ${_tier.value.label} plan. Thank you!"
            else -> "No purchase was found for the Google account that is signed in to the Play Store."
        }
    }

    /** Reads owned purchases, then the plans on sale. False when Play could not be asked. */
    private suspend fun sync(): Boolean = lock.withLock {
        try {
            // "" = everything was read; a time-out is a failure too.
            val problem = withTimeoutOrNull(TIMEOUT_MS) { connect() ?: readPurchases() ?: "" } ?: NOT_REACHED
            if (problem.isNotEmpty()) { _shop.update { it.copy(loading = false, problem = problem) }; return@withLock false }
            withTimeoutOrNull(TIMEOUT_MS) { readPlans() }
            _shop.update { s ->
                val prices = details.mapNotNull { (t, d) -> priceOf(t, d)?.let { t to it } }.toMap()
                s.copy(prices = prices, loading = false, problem = if (prices.isEmpty()) "Google Play has no plans for this app version yet." else null)
            }
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "billing unavailable", e)
            _shop.update { it.copy(loading = false, problem = NOT_REACHED) }
            false
        }
    }

    /** Null when connected, else the reason. */
    private suspend fun connect(): String? {
        if (client.isReady) return null
        val r = suspendCancellableCoroutine<BillingResult?> { c ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) { if (c.isActive) c.resume(result) }
                override fun onBillingServiceDisconnected() { if (c.isActive) c.resume(null) }
            })
        }
        return if (r?.responseCode == BillingResponseCode.OK) null else reason(r)
    }

    private suspend fun readPurchases(): String? {
        val all = mutableListOf<Purchase>()
        for (type in listOf(ProductType.SUBS, ProductType.INAPP)) {
            val (result, list) = suspendCancellableCoroutine { c ->
                client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) { r, l -> if (c.isActive) c.resume(r to l) }
            }
            // Keep the last known plan when Play can't answer; only a full answer may take it away.
            if (result.responseCode != BillingResponseCode.OK) return reason(result)
            all += list
        }
        apply(all)
        return null
    }

    private fun apply(all: List<Purchase>) {
        owned = all.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val t = Tier.best(owned.flatMap { it.products })
        prefs.edit().putString(KEY_TIER, t.id).apply()
        _tier.value = t
        owned.filter { !it.isAcknowledged }.forEach(::acknowledge)
    }

    private fun acknowledge(p: Purchase) =
        client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { r ->
            // Not fatal: every launch and return to the app tries again.
            if (r.responseCode != BillingResponseCode.OK) Log.w(TAG, "acknowledge failed: ${r.responseCode} ${r.debugMessage}")
        }

    private suspend fun readPlans() {
        val found = mutableMapOf<Tier, ProductDetails>()
        // Subscriptions and one-time products can't share one request.
        for ((subs, plans) in Tier.PLANS.groupBy { it.subscription }) {
            val products = plans.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it.productId!!).setProductType(if (subs) ProductType.SUBS else ProductType.INAPP).build() }
            val list = suspendCancellableCoroutine<List<ProductDetails>> { c ->
                client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(products).build()) { r, res ->
                    if (r.responseCode != BillingResponseCode.OK) Log.w(TAG, "plans: ${r.responseCode} ${r.debugMessage}")
                    res.unfetchedProductList.forEach { Log.w(TAG, "plan not on sale: ${it.productId} (${it.statusCode})") }
                    if (c.isActive) c.resume(res.productDetailsList)
                }
            }
            list.forEach { d -> Tier.byProduct(d.productId)?.let { found[it] = d } }
        }
        details = found
    }

    /** The regular recurring price, or the one-time price, exactly as Play formats it for this player. */
    private fun priceOf(t: Tier, d: ProductDetails): String? =
        if (t.subscription) basePlan(d)?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
        else d.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice

    private fun basePlan(d: ProductDetails) = d.subscriptionOfferDetails?.let { o -> o.firstOrNull { it.offerId == null } ?: o.firstOrNull() }

    override fun buy(activity: Activity, plan: Tier) {
        val d = details[plan]
        val token = d?.let { if (plan.subscription) basePlan(it)?.offerToken else it.oneTimePurchaseOfferDetailsList?.firstOrNull()?.offerToken }
        if (d == null) { _messages.trySend(_shop.value.problem ?: NOT_REACHED); refresh(); return }
        val product = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
        token?.let(product::setOfferToken)
        val flow = BillingFlowParams.newBuilder()
        // Another plan replaces the running subscription; its unused time is carried over.
        val old = owned.firstOrNull { p -> p.products.any { Tier.byProduct(it)?.subscription == true } }
        val oldId = old?.products?.firstOrNull()
        if (plan.subscription && old != null && oldId != null && oldId != plan.productId) {
            product.setSubscriptionProductReplacementParams(
                SubscriptionProductReplacementParams.newBuilder().setOldProductId(oldId)
                    .setReplacementMode(SubscriptionProductReplacementParams.ReplacementMode.WITH_TIME_PRORATION).build(),
            )
            flow.setSubscriptionUpdateParams(BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(old.purchaseToken).build())
        }
        val r = client.launchBillingFlow(activity, flow.setProductDetailsParamsList(listOf(product.build())).build())
        if (r.responseCode != BillingResponseCode.OK) _messages.trySend(reason(r)) else _shop.update { it.copy(busy = true) }
    }

    private fun onPurchases(result: BillingResult, purchases: List<Purchase>) {
        _shop.update { it.copy(busy = false) }
        when (result.responseCode) {
            BillingResponseCode.OK -> {
                if (purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING })
                    _messages.trySend("Your payment is pending. The plan starts as soon as Google Play confirms it.")
                val bought = Tier.best(purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.flatMap { it.products })
                if (bought.paid) _messages.trySend("Welcome to Premium: ${bought.label} plan. Ads are off and your daily reviews are raised.")
                refresh()
            }
            BillingResponseCode.USER_CANCELED -> Unit
            BillingResponseCode.ITEM_ALREADY_OWNED -> { _messages.trySend("You already own this plan. It has been restored."); refresh() }
            else -> _messages.trySend(reason(result))
        }
    }

    private fun reason(r: BillingResult?): String {
        Log.w(TAG, "billing: ${r?.responseCode} ${r?.debugMessage}")
        return when (r?.responseCode) {
            BillingResponseCode.BILLING_UNAVAILABLE -> "Purchases need the Google Play Store with a signed-in Google account, and the app installed from Play."
            BillingResponseCode.ITEM_UNAVAILABLE -> "This plan isn't on sale in your country yet."
            BillingResponseCode.DEVELOPER_ERROR -> "Google Play doesn't accept purchases from this copy of the app. Install it from the Play Store."
            else -> NOT_REACHED
        }
    }

    private companion object {
        const val TAG = "MrChessBilling"
        const val KEY_TIER = "play_tier"
        const val TIMEOUT_MS = 15_000L
        const val NOT_REACHED = "Google Play can't be reached. Check your connection and try again."
    }
}
