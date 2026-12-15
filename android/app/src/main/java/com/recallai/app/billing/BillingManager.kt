package com.recallai.app.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.recallai.core.billing.Entitlements
import com.recallai.core.billing.Plan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One purchasable option as shown on the paywall (price text comes from Google Play, never hard-coded). */
data class PlanOffer(
    val plan: Plan,
    val basePlanId: String,
    val formattedPrice: String,
    val billingPeriod: String,
    val details: ProductDetails,
    val offerToken: String,
    /** Price in micros and ISO currency, from Google Play. Used only to compare monthly vs yearly. */
    val priceMicros: Long = 0L,
    val currencyCode: String = "",
)

enum class BillingAvailability { CONNECTING, AVAILABLE, UNAVAILABLE }

/**
 * Google Play Billing (Library 8). The plan computed here is for the UI only; the server
 * independently verifies the purchase token before granting paid AI usage.
 * Test with license testers / test tracks only — never real purchases during development.
 */
class BillingManager(context: Context, private val scope: CoroutineScope) : PurchasesUpdatedListener {

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private val _plan = MutableStateFlow(Plan.FREE)
    val plan: StateFlow<Plan> = _plan.asStateFlow()

    private val _offers = MutableStateFlow<List<PlanOffer>>(emptyList())
    val offers: StateFlow<List<PlanOffer>> = _offers.asStateFlow()

    private val _availability = MutableStateFlow(BillingAvailability.CONNECTING)
    val availability: StateFlow<BillingAvailability> = _availability.asStateFlow()

    /** Token of the active subscription, sent to our server for verification. */
    @Volatile var activePurchaseToken: String? = null
        private set

    private var retries = 0

    fun start() {
        if (client.isReady) return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    retries = 0
                    _availability.value = BillingAvailability.AVAILABLE
                    refreshPurchases()
                    loadOffers()
                } else {
                    Log.w("Recall", "Billing unavailable: ${result.responseCode} ${result.debugMessage}")
                    _availability.value = BillingAvailability.UNAVAILABLE
                }
            }

            override fun onBillingServiceDisconnected() {
                if (retries++ < 4) scope.launch { delay(1000L shl retries); start() }
                else _availability.value = BillingAvailability.UNAVAILABLE
            }
        })
    }

    fun refreshPurchases() {
        if (!client.isReady) return
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handlePurchases(purchases)
        }
    }

    private fun loadOffers() {
        val products = listOf(Entitlements.PRODUCT_PRO, Entitlements.PRODUCT_ULTRA).map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.SUBS).build()
        }
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(products).build()) { result, queryResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            _offers.value = queryResult.productDetailsList.flatMap { details ->
                val plan = Entitlements.planForProduct(details.productId)
                details.subscriptionOfferDetails.orEmpty()
                    // Base plans only (no promotional offers): offerId == null.
                    .filter { it.offerId == null }
                    .mapNotNull { offer ->
                        val phase = offer.pricingPhases.pricingPhaseList.lastOrNull() ?: return@mapNotNull null
                        PlanOffer(plan, offer.basePlanId, phase.formattedPrice, phase.billingPeriod, details, offer.offerToken, phase.priceAmountMicros, phase.priceCurrencyCode)
                    }
            }.sortedWith(compareBy<PlanOffer> { it.plan.ordinal }.thenBy { it.billingPeriod })
        }
    }

    fun launchPurchase(activity: Activity, offer: PlanOffer) {
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(offer.details)
            .setOfferToken(offer.offerToken)
            .build()
        val builder = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(productParams))
        // Upgrading/downgrading between Pro and Ultra replaces the existing subscription.
        val old = activePurchaseToken
        if (old != null && _plan.value != Plan.FREE && _plan.value != offer.plan) {
            builder.setSubscriptionUpdateParams(
                BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                    .setOldPurchaseToken(old)
                    .setSubscriptionReplacementMode(BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.CHARGE_PRORATED_PRICE)
                    .build(),
            )
        }
        client.launchBillingFlow(activity, builder.build())
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) handlePurchases(purchases)
        else if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) refreshPurchases()
    }

    private fun handlePurchases(purchases: List<Purchase>) {
        val active = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        for (p in active) {
            if (!p.isAcknowledged) {
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { r ->
                    if (r.responseCode != BillingClient.BillingResponseCode.OK) Log.w("Recall", "Acknowledge failed: ${r.debugMessage}")
                }
            }
        }
        val best = active.maxByOrNull { Entitlements.resolve(it.products).ordinal }
        _plan.value = best?.let { Entitlements.resolve(it.products) } ?: Plan.FREE
        activePurchaseToken = best?.purchaseToken
    }

    fun end() {
        if (client.isReady) client.endConnection()
    }
}
