package dev.nattle.waystone

import androidx.activity.ComponentActivity
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.orhanobut.logger.Logger
import dev.nattle.waystone.feature.support.domain.SupportTipOption

/** Android-only Play Billing integration for optional, consumable support tips. */
internal class AndroidSupportTipBillingController(
    private val activity: ComponentActivity,
    clientFactory: (PurchasesUpdatedListener) -> SupportTipBillingClient = { listener ->
        PlaySupportTipBillingClient(activity, listener)
    },
    private val onOptionsChanged: (isLoading: Boolean, options: List<SupportTipOption>) -> Unit,
) {
    private val listener = PurchasesUpdatedListener { billingResult, purchases ->
        if (isClosed) return@PurchasesUpdatedListener
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            purchases.orEmpty().forEach(::processPurchase)
        } else if (billingResult.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) {
            Logger.t(TAG).w("Play Billing purchase update failed: %s", billingResult.debugMessage)
        }
    }
    private val billingClient = clientFactory(listener)
    private val consumingPurchaseTokens = mutableSetOf<String>()
    private var isConnecting = false
    private var isConnected = false
    private var isClosed = false
    private var pendingTipProductId: String? = null

    fun refresh() {
        if (isClosed) return
        onOptionsChanged(true, emptyList())
        if (isConnected) {
            queryTipProducts()
        } else if (!isConnecting) {
            isConnecting = true
            billingClient.startConnection(
                object : BillingClientStateListenerAdapter() {
                    override fun onSetupFinished(responseCode: Int, debugMessage: String) {
                        if (isClosed) return
                        isConnecting = false
                        isConnected = responseCode == BillingClient.BillingResponseCode.OK
                        if (isConnected) {
                            Logger.t(TAG).i("Connected to Google Play Billing")
                            queryTipProducts()
                            queryAndConsumeOutstandingTips()
                            pendingTipProductId?.let { productId ->
                                pendingTipProductId = null
                                launchTip(productId)
                            }
                        } else {
                            Logger.t(TAG).w("Could not connect to Play Billing: %s", debugMessage)
                            onOptionsChanged(false, emptyList())
                        }
                    }

                    override fun onDisconnected() {
                        if (isClosed) return
                        isConnected = false
                        Logger.t(TAG).w("Disconnected from Google Play Billing")
                    }
                }
            )
        }
    }

    fun launchTip(productId: String) {
        if (isClosed) return
        if (productId !in TIP_PRODUCT_IDS) {
            Logger.t(TAG).w("Ignoring unknown support tip product: %s", productId)
            return
        }
        if (!isConnected) {
            pendingTipProductId = productId
            refresh()
            return
        }

        // ProductDetails can become stale, so query again immediately before launching checkout.
        queryTipProduct(productId) { details ->
            val offer = details?.oneTimePurchaseOfferDetailsList?.firstOrNull()
            if (details == null || offer == null) {
                Logger.t(TAG).w("No Play Billing offer is available for %s", productId)
                return@queryTipProduct
            }
            val offerToken = offer.offerToken
            if (offerToken.isNullOrBlank()) {
                Logger.t(TAG).w("Play Billing returned an offer without a token for %s", productId)
                return@queryTipProduct
            }
            val params =
                BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(details)
                    .setOfferToken(offerToken)
                    .build()
            val result =
                billingClient.launchBillingFlow(
                    activity,
                    BillingFlowParams.newBuilder()
                        .setProductDetailsParamsList(listOf(params))
                        .build(),
                )
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                Logger.t(TAG).w("Could not launch tip purchase: %s", result.debugMessage)
            }
        }
    }

    fun close() {
        if (isClosed) return
        isClosed = true
        Logger.t(TAG).i("Closing Play Billing controller and discarding queued checkout")
        pendingTipProductId = null
        isConnected = false
        billingClient.endConnection()
    }

    private fun queryTipProducts() {
        val products = TIP_PRODUCT_IDS.map(::productQuery)
        billingClient.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(products).build()
        ) { billingResult, result ->
            if (isClosed) return@queryProductDetailsAsync
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                Logger.t(TAG).w("Could not load tip products: %s", billingResult.debugMessage)
                onOptionsChanged(false, emptyList())
                return@queryProductDetailsAsync
            }
            val detailsById = result.productDetailsList.associateBy(ProductDetails::getProductId)
            val options = TIP_PRODUCT_IDS.mapNotNull { productId ->
                val details = detailsById[productId] ?: return@mapNotNull null
                val price =
                    details.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice
                        ?: return@mapNotNull null
                SupportTipOption(productId = productId, formattedPrice = price)
            }
            if (options.isEmpty()) {
                Logger.t(TAG).w("No configured Google Play tip products were returned")
            } else {
                Logger.t(TAG).i("Loaded %d Google Play tip options", options.size)
            }
            onOptionsChanged(false, options)
        }
    }

    private fun queryTipProduct(productId: String, onResult: (ProductDetails?) -> Unit) {
        billingClient.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder()
                .setProductList(listOf(productQuery(productId)))
                .build()
        ) { billingResult, result ->
            if (isClosed) return@queryProductDetailsAsync
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                Logger.t(TAG)
                    .w(
                        "Could not refresh %s before checkout: %s",
                        productId,
                        billingResult.debugMessage,
                    )
                onResult(null)
            } else {
                onResult(result.productDetailsList.firstOrNull())
            }
        }
    }

    private fun queryAndConsumeOutstandingTips() {
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { billingResult, purchases ->
            if (isClosed) return@queryPurchasesAsync
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                Logger.t(TAG)
                    .w("Could not check previous tip purchases: %s", billingResult.debugMessage)
                return@queryPurchasesAsync
            }
            purchases.forEach(::processPurchase)
        }
    }

    private fun processPurchase(purchase: com.android.billingclient.api.Purchase) {
        if (isClosed) return
        if (
            purchase.purchaseState != com.android.billingclient.api.Purchase.PurchaseState.PURCHASED
        ) {
            Logger.t(TAG).i("Support tip purchase is pending")
            return
        }
        if (purchase.productsList.none { it.productId in TIP_PRODUCT_IDS }) return
        if (!consumingPurchaseTokens.add(purchase.purchaseToken)) return

        billingClient.consumeAsync(
            ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        ) { billingResult, _ ->
            consumingPurchaseTokens.remove(purchase.purchaseToken)
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Logger.t(TAG).i("Consumed optional support tip purchase")
            } else {
                Logger.t(TAG)
                    .w("Could not consume support tip purchase: %s", billingResult.debugMessage)
            }
        }
    }

    private fun productQuery(productId: String) =
        QueryProductDetailsParams.Product.newBuilder()
            .setProductId(productId)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

    private abstract class BillingClientStateListenerAdapter : BillingClientStateListener {
        final override fun onBillingSetupFinished(billingResult: BillingResult) {
            onSetupFinished(billingResult.responseCode, billingResult.debugMessage)
        }

        final override fun onBillingServiceDisconnected() = onDisconnected()

        abstract fun onSetupFinished(responseCode: Int, debugMessage: String)

        abstract fun onDisconnected()
    }

    private companion object {
        const val TAG = "SupportTipBilling"
        val TIP_PRODUCT_IDS = listOf("support_tip_2", "support_tip_5", "support_tip_10")
    }
}
