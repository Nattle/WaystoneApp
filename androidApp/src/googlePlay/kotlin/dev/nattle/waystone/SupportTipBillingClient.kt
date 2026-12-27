package dev.nattle.waystone

import android.app.Activity
import com.android.billingclient.api.*

/** Narrow platform boundary so lifecycle regressions can delay actual Billing callbacks. */
internal interface SupportTipBillingClient {
    fun startConnection(listener: BillingClientStateListener)

    fun endConnection()

    fun queryProductDetailsAsync(
        params: QueryProductDetailsParams,
        listener: ProductDetailsResponseListener,
    )

    fun queryPurchasesAsync(params: QueryPurchasesParams, listener: PurchasesResponseListener)

    fun consumeAsync(params: ConsumeParams, listener: ConsumeResponseListener)

    fun launchBillingFlow(activity: Activity, params: BillingFlowParams): BillingResult
}

internal class PlaySupportTipBillingClient(activity: Activity, listener: PurchasesUpdatedListener) :
    SupportTipBillingClient {
    private val client =
        BillingClient.newBuilder(activity)
            .setListener(listener)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .enableAutoServiceReconnection()
            .build()

    override fun startConnection(listener: BillingClientStateListener) =
        client.startConnection(listener)

    override fun endConnection() = client.endConnection()

    override fun queryProductDetailsAsync(
        params: QueryProductDetailsParams,
        listener: ProductDetailsResponseListener,
    ) = client.queryProductDetailsAsync(params, listener)

    override fun queryPurchasesAsync(
        params: QueryPurchasesParams,
        listener: PurchasesResponseListener,
    ) = client.queryPurchasesAsync(params, listener)

    override fun consumeAsync(params: ConsumeParams, listener: ConsumeResponseListener) =
        client.consumeAsync(params, listener)

    override fun launchBillingFlow(activity: Activity, params: BillingFlowParams) =
        client.launchBillingFlow(activity, params)
}
