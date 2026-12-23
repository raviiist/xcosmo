package com.dhruvaxtechnologies.xcosmo.data

import android.app.Activity
import android.content.Context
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
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * 10-day free trial from install, then a one-time Google Play purchase unlocks the full app.
 * The trial starts at the first install time, so clearing data does not restart it.
 */
class Billing(private val context: Context, private val scope: CoroutineScope) : PurchasesUpdatedListener {
    companion object {
        const val PRODUCT_ID = "xcosmo_full_unlock"
        const val TRIAL_DAYS = 10
    }

    private val sp = context.getSharedPreferences("xc_billing", Context.MODE_PRIVATE)
    /** Developer edition (build type "devunlocked"): everything unlocked, no trial, no purchase needed. */
    val devEdition: Boolean = com.dhruvaxtechnologies.xcosmo.BuildConfig.DEV_UNLOCK
    private val _unlocked = MutableStateFlow(devEdition || sp.getBoolean("unlocked", false))
    val unlocked: StateFlow<Boolean> = _unlocked
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    private var details: ProductDetails? = null

    /** Plain-words state of the Play Store connection, for System health. */
    private val _state = MutableStateFlow("not connected yet")
    val state: StateFlow<String> = _state

    // Reconnection is handled here (one attempt at a time, with back-off) instead of the library's
    // automatic reconnection, whose internal timer crashed on some phones after the Play Store
    // service disconnected ("This stopwatch is already running").
    private fun newClient() = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()
    @Volatile private var client = newClient()
    private val connecting = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var retries = 0

    // ---- trial ----
    private val installedAt: Long = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
    }.getOrDefault(System.currentTimeMillis())

    fun trialDaysLeft(now: Long = System.currentTimeMillis()): Int {
        val used = TimeUnit.MILLISECONDS.toDays(now - installedAt).toInt()
        return (TRIAL_DAYS - used).coerceAtLeast(0)
    }

    val trialActive: Boolean get() = trialDaysLeft() > 0

    // ---- Play Billing ----
    fun start() {
        if (devEdition && _state.value == "not connected yet") _state.value = "developer edition (unlocked, no store needed)"
        if (runCatching { client.isReady }.getOrDefault(false)) { scope.launch { runCatching { refresh() } }; return }
        if (!connecting.compareAndSet(false, true)) return          // a connection attempt is already running
        _state.value = "connecting to Google Play…"
        try {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    connecting.set(false)
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        retries = 0
                        _state.value = "connected"
                        scope.launch { runCatching { refresh() } }
                    } else {
                        _state.value = "Google Play answered: ${result.debugMessage.ifBlank { "code ${result.responseCode}" }}"
                        retryLater()
                    }
                }
                override fun onBillingServiceDisconnected() {
                    connecting.set(false)
                    _state.value = "disconnected — reconnecting"
                    retryLater()
                }
            })
        } catch (e: Exception) {
            connecting.set(false)
            _state.value = "could not connect: ${e.message}"
            com.dhruvaxtechnologies.xcosmo.Diagnostics.log("billing start: $e")
            retryLater()
        }
    }

    private fun retryLater() {
        if (retries >= 5) return                                  // try again next time the app opens
        val wait = 2_000L shl retries                             // 2 s, 4 s, 8 s, 16 s, 32 s
        retries++
        scope.launch { kotlinx.coroutines.delay(wait); start() }
    }

    /** Throw away a client that the library left in a bad state and connect again. */
    fun recover() {
        runCatching { client.endConnection() }
        client = newClient()
        connecting.set(false)
        retries = 0
        _state.value = "reconnecting after a Play Store glitch"
        scope.launch { kotlinx.coroutines.delay(3_000); start() }
    }

    suspend fun refresh() {
        if (!runCatching { client.isReady }.getOrDefault(false)) return
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT_ID)
                .setProductType(BillingClient.ProductType.INAPP).build())).build()
        val pd = client.queryProductDetails(params)
        details = pd.productDetailsList?.firstOrNull()
        _price.value = details?.oneTimePurchaseOfferDetails?.formattedPrice
        val owned = client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build())
        if (owned.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            val has = owned.purchasesList.any { PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
            owned.purchasesList.forEach { handle(it) }
            if (!has && _unlocked.value) setUnlocked(false)   // refunded / revoked
        }
    }

    fun buy(activity: Activity) {
        val d = details
        if (d == null) {
            _message.value = "The store is not available right now. Check your internet connection and try again."
            start()
            return
        }
        val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build())).build()
        client.launchBillingFlow(activity, flow)
    }

    fun restore() {
        _message.value = null
        scope.launch {
            refresh()
            _message.value = if (_unlocked.value) "Purchase restored. Thank you!" else "No earlier purchase found for this Google account."
        }
    }

    fun clearMessage() { _message.value = null }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { handle(it) }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { refresh() }
            BillingClient.BillingResponseCode.USER_CANCELED -> { }
            else -> _message.value = "Purchase did not complete (${result.debugMessage.ifBlank { "code ${result.responseCode}" }})."
        }
    }

    private fun handle(p: Purchase) {
        if (PRODUCT_ID !in p.products) return
        when (p.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                setUnlocked(true)
                if (!p.isAcknowledged) scope.launch {
                    client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
                }
            }
            Purchase.PurchaseState.PENDING ->
                _message.value = "Payment pending. The app unlocks as soon as Google Play confirms it."
            else -> { }
        }
    }

    private fun setUnlocked(v: Boolean) {
        if (devEdition) { _unlocked.value = true; return }
        _unlocked.value = v
        sp.edit().putBoolean("unlocked", v).apply()
    }
}
