package dev.nattle.waystone

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.android.billingclient.api.*
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SupportTipBillingInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val client = RecordingBillingClient()
    private lateinit var purchases: PurchasesUpdatedListener
    private val options = mutableListOf<Pair<Boolean, List<SupportTipOption>>>()

    private fun controller() =
        AndroidSupportTipBillingController(
            compose.activity,
            clientFactory = { listener ->
                purchases = listener
                client
            },
            onOptionsChanged = { loading, values -> options.add(loading to values) },
        )

    private fun result(code: Int = BillingClient.BillingResponseCode.OK) =
        BillingResult.newBuilder().setResponseCode(code).build()

    private fun connect(controller: AndroidSupportTipBillingController) {
        controller.refresh()
        client.connection!!.onBillingSetupFinished(result())
    }

    private fun purchase(pending: Boolean = false, product: String = "support_tip_2") =
        Purchase(
            """{"productIds":["$product"],"purchaseToken":"fixture-token","purchaseState":${if (pending) 4 else 0}}""",
            "",
        )

    @Test
    fun lateConnectionAfterCloseCannotQueryConsumeOrCheckout() {
        val controller = controller()
        controller.launchTip("support_tip_2")
        val before = options.toList()
        controller.close()
        controller.close()
        client.connection!!.onBillingSetupFinished(result())
        purchases.onPurchasesUpdated(result(), listOf(purchase()))
        controller.refresh()
        controller.launchTip("support_tip_2")
        assertEquals(before, options)
        assertEquals(0, client.productQueries.size)
        assertEquals(0, client.consumptions.size)
        assertEquals(0, client.launches)
        assertEquals(1, client.closes)
    }

    @Test
    fun lateProductAndPurchaseQueriesAfterCloseAreIgnored() {
        val controller = controller()
        connect(controller)
        val before = options.toList()
        controller.close()
        client.productQueries
            .single()
            .onProductDetailsResponse(
                result(),
                QueryProductDetailsResult.create(emptyList(), emptyList()),
            )
        client.purchaseQuery!!.onQueryPurchasesResponse(result(), listOf(purchase()))
        assertEquals(before, options)
        assertTrue(client.consumptions.isEmpty())
    }

    @Test
    fun failedConnectionCanRetryAndRefreshDoesNotStartDuplicateConnections() {
        val controller = controller()
        controller.refresh()
        controller.refresh()
        assertEquals(1, client.connections)
        client.connection!!.onBillingSetupFinished(
            result(BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE)
        )
        assertEquals(false to emptyList<SupportTipOption>(), options.last())
        controller.refresh()
        assertEquals(2, client.connections)
        client.connection!!.onBillingSetupFinished(result())
        assertEquals(1, client.productQueries.size)
        client.connection!!.onBillingServiceDisconnected()
        controller.refresh()
        assertEquals(3, client.connections)
        controller.close()
    }

    @Test
    fun pendingCancelledAndUnrelatedPurchasesAreNotConsumedButCompletionIs() {
        val controller = controller()
        connect(controller)
        purchases.onPurchasesUpdated(
            result(),
            listOf(purchase(pending = true), purchase(product = "unrelated")),
        )
        purchases.onPurchasesUpdated(
            result(BillingClient.BillingResponseCode.USER_CANCELED),
            listOf(purchase()),
        )
        assertTrue(client.consumptions.isEmpty())
        purchases.onPurchasesUpdated(result(), listOf(purchase()))
        assertEquals(1, client.consumptions.size)
        controller.close()
    }

    @Test
    fun duplicateCallbacksConsumeOnceAndFailedConsumptionCanRetry() {
        val controller = controller()
        connect(controller)
        val completed = purchase()
        purchases.onPurchasesUpdated(result(), listOf(completed, completed))
        client.purchaseQuery!!.onQueryPurchasesResponse(result(), listOf(completed))
        assertEquals(1, client.consumptions.size)
        client.consumptions
            .last()
            .onConsumeResponse(
                result(BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE),
                completed.purchaseToken,
            )
        purchases.onPurchasesUpdated(result(), listOf(completed))
        assertEquals(2, client.consumptions.size)
        client.consumptions.last().onConsumeResponse(result(), completed.purchaseToken)
        // A later purchase has a new token and must remain consumable.
        purchases.onPurchasesUpdated(
            result(),
            listOf(Purchase(completed.originalJson.replace("fixture-token", "repeat-token"), "")),
        )
        assertEquals(3, client.consumptions.size)
        controller.close()
    }

    private class RecordingBillingClient : SupportTipBillingClient {
        var connection: BillingClientStateListener? = null
        var purchaseQuery: PurchasesResponseListener? = null
        val productQueries = mutableListOf<ProductDetailsResponseListener>()
        val consumptions = mutableListOf<ConsumeResponseListener>()
        var connections = 0
        var closes = 0
        var launches = 0

        override fun startConnection(listener: BillingClientStateListener) {
            connections++
            connection = listener
        }

        override fun endConnection() {
            closes++
        }

        override fun queryProductDetailsAsync(
            params: QueryProductDetailsParams,
            listener: ProductDetailsResponseListener,
        ) {
            productQueries.add(listener)
        }

        override fun queryPurchasesAsync(
            params: QueryPurchasesParams,
            listener: PurchasesResponseListener,
        ) {
            purchaseQuery = listener
        }

        override fun consumeAsync(params: ConsumeParams, listener: ConsumeResponseListener) {
            consumptions.add(listener)
        }

        override fun launchBillingFlow(
            activity: Activity,
            params: BillingFlowParams,
        ): BillingResult {
            launches++
            return BillingResult.newBuilder().setResponseCode(0).build()
        }
    }
}
