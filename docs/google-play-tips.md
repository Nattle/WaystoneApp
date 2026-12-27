# Google Play support tips

Tips are available only in the Google-enabled Android distribution. The
`-PgooglePlayServices=false` build excludes Play Billing and never reveals tip controls.

The Android app offers optional, consumable one-time tip products in About, revealed by
tapping the version text five times. Closing About hides the tip controls again.
Google Play handles checkout and supplies each product's localized price. A tip is a voluntary
contribution; it grants no features, content, or other app entitlement. iOS does not show this
Android-only setting.

## Play Console setup

Create these one-time products for the Android app in Google Play Console:

| Product ID | Suggested amount |
| --- | ---: |
| `support_tip_2` | 2 |
| `support_tip_5` | 5 |
| `support_tip_10` | 10 |

Set the price and available regions for each product in Play Console. The app displays the
localized prices returned by Play and only shows products that Play returns to the current user.
Play Billing starts from configured product IDs and does not provide a field for arbitrary
user-entered amounts. To offer more amounts, add another one-time product ID in Play Console and
in `AndroidSupportTipBillingController`.

These products are consumable so the user can buy the same tip again. The app consumes completed
tip purchases and does not record them as feature entitlements. The tip UI is only enabled in the
Android app composition root; shared About code remains platform-neutral.

## Test with a local development build

The ordinary `debug` build uses application ID `dev.nattle.waystone.dev` so it can be installed
alongside the Play app. Google license testers can sideload debug-signed builds, but the package
name must match an app configured in Play Console. For testing against the production app's
products, use the `billingTest` build variant: it uses application ID `dev.nattle.waystone`,
inherits the debug signing configuration, disables Firebase collection, and carries Google's
`INTERNAL_TESTING` release restriction. It cannot be installed alongside the production app on
the same device, and its debug signature cannot update a Play-installed production copy. Use a
separate test device or uninstall the production copy first.

Before testing:

1. Publish a version containing Play Billing to a Play test track for the production app. Google
   requires a published Billing-enabled version before enabling product configuration.
2. Create and activate the three one-time products in that app's Play Console catalog.
3. Add the tester's Google account under Play Console license testing and sign into that account
   in the Play Store on the device.
4. Build and sideload `billingTest`, for example with
   `./gradlew :androidApp:assembleBillingTest`.
5. In the Play purchase sheet, use the license tester's test instruments. Check approval, decline,
   cancellation, delayed payment completion, and repeat purchases to confirm pending tips aren't
   consumed early and completed tips can be bought again. License tester purchases use the normal
   Play purchase flow without charging real money.

Google requires the Play Store app on the device. If multiple Google accounts are present, Play may
use the account that downloaded the app, so keep the license tester account unambiguous. Purchases
in a test track are real charges for accounts that are not license testers. Google also refunds
license-tester purchases if the app does not acknowledge them within three minutes; consuming a
completed consumable acknowledges it.

References: [test Billing integrations](https://developer.android.com/google/play/billing/test),
[get ready for Play Billing](https://developer.android.com/google/play/billing/getting-ready), and
[release audience restrictions](https://developer.android.com/google/play/release-audience-restriction).

## Handoff: remaining work before production

This checklist is for taking the implementation from the repository into Play Console. Repository
changes do not create Play products, configure a payments profile, upload builds, or publish a
release. Product setup and release actions below must be completed in the Play Console account for
the production app.

### 1. Confirm the product and account details

- Decide which suggested amounts to offer and the supported countries/regions. The current app
  expects the three IDs in the table above; choosing different amounts means changing the IDs in
  code and Play Console together.
- Confirm the support-tip wording and localized product names/descriptions. Make clear that the
  payment is optional and does not unlock features, content, badges, or services.
- In Play Console, open the production app with package name `dev.nattle.waystone`. Products belong
  to a specific app. The development package `dev.nattle.waystone.dev` has a different catalog;
  the `billingTest` variant uses the production package to test the production catalog.

### 2. Complete the Play payments profile

If it is not already complete, create or link the Google Payments profile for the developer account.
Enter the required merchant/business identity, payout bank details, and tax information for the
account's country, then resolve any Play Console payments or verification prompts. In-app product
sales cannot be configured until the required payments setup is complete.

### 3. Upload a Billing-enabled app to a test track

Google requires a version of the app that includes Play Billing to be published to a Play track
before the in-app product catalog can be configured. Use the normal Android release workflow in
[`README.md`](../README.md): prepare the stable version on `develop`, configure the release secrets,
and run `scripts/release.sh`. That workflow creates a GitHub Release with a signed, minified AAB and
APK; it does not publish to Play Console. Upload the signed AAB to the production app's internal
testing track and roll out the internal test release. Use license testers for purchase checks so
the purchases use Google's test instruments.

### 4. Create and activate the tip products

In Play Console, open **Monetize with Play > Products > One-time products** for the production app.
Create one one-time product for each implemented product ID:

| Product ID | Suggested product name |
| --- | --- |
| `support_tip_2` | Support tip – $2 |
| `support_tip_5` | Support tip – $5 |
| `support_tip_10` | Support tip – $10 |

For each product:

1. Use the exact product ID (IDs cannot be changed after creation).
2. Add a clear title and description in the languages you support. State that the tip is optional
   and gives no in-app benefit.
3. Configure the **Buy** purchase option, set the base price, and select the countries/regions
   where it is available. Review localized prices and any tax/compliance prompts.
4. Activate the product and its purchase option. Draft or inactive products are not offered to the
   app by Play Billing.

The amounts in the table are suggestions, not fixed currency values: Play applies regional pricing,
and the app displays the localized price returned by Play. The current integration offers only
these configured products. Play Billing does not let this app set an arbitrary user-entered amount;
to add another amount, add a new product ID in Play Console and in
`AndroidSupportTipBillingController`.

### 5. Configure testers and verify the Play flow

- Add the Google accounts that will test purchases under Play Console **Settings > License
  testing**. Also add testers to the internal testing track and have them accept its opt-in link if
  they will install from Play.
- Verify the Play Store app is installed and signed into the license tester account on each test
  device. If several accounts are on the device, confirm Play is using the intended one.
- Test the internal-track release purchase flow with license testers. Cover successful purchase,
  decline, cancellation, a pending payment, and buying the same tip again. Confirm a pending purchase
  is not treated as complete and completed consumable tips can be purchased again.
- Keep non-license-test accounts off purchase checks: purchases on test tracks by those accounts
  are real charges. A license tester's test purchase should use the test payment instruments.

### 6. Roll out to production

After test-track verification, prepare the production release using the release process in
[`README.md`](../README.md), upload the signed AAB to the production track, and complete Play's
release review and rollout steps. Confirm the three products and their purchase options remain
active and available in the intended regions. Once the app is available, check the live listing and
purchase sheet, then monitor orders, refunds, and payout status in Play Console.

## Official references

- [Test your Google Play Billing integration](https://developer.android.com/google/play/billing/test)
- [Get ready to use Play Billing](https://developer.android.com/google/play/billing/getting-ready)
- [Restrict an app to internal testing](https://developer.android.com/google/play/release-audience-restriction)
- [Create and manage one-time products](https://support.google.com/googleplay/android-developer/answer/16430488)
- [Set up a payments profile](https://support.google.com/googleplay/android-developer/answer/3092739)
- [Set up an internal testing track](https://support.google.com/googleplay/android-developer/answer/9845334)

## Automated callback regressions

`SupportTipBillingInstrumentedTest` uses the production controller with a recording implementation
of its narrow Billing boundary. It covers callbacks after close, connection failure/retry,
pending/cancelled/unrelated purchases, duplicate callbacks during consumption, consumption retry,
and a repeat purchase with a new token. Run it through `python3 scripts/android-regressions.py` on
a disposable emulator. The controller ignores callbacks after close and clears queued checkout.
These checks do not contact Google Play or establish purchase-sheet/product configuration readiness;
retain the license-tester checks above.

`AboutSupportTipInstrumentedTest` checks that four version taps keep tips hidden, the fifth
reveals them, selection forwards the product ID, dismissing/reopening resets the reveal, and
platforms without tip support never expose the controls. It is included in the same regression
runner. To test checkout manually, open About and tap the version text five times first.
