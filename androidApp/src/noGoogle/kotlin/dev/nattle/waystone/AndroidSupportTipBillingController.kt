package dev.nattle.waystone

import androidx.activity.ComponentActivity
import com.orhanobut.logger.Logger
import dev.nattle.waystone.feature.support.domain.SupportTipOption

/** Play checkout is unavailable in the distribution without Google services. */
internal class AndroidSupportTipBillingController(
    activity: ComponentActivity,
    private val onOptionsChanged: (isLoading: Boolean, options: List<SupportTipOption>) -> Unit,
) {
    fun refresh() = onOptionsChanged(false, emptyList())

    fun launchTip(productId: String) {
        Logger.t("WaystoneBilling").d("Google services excluded; billing disabled")
    }

    fun close() = Unit
}
