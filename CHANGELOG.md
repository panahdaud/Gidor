# Changelog

All notable changes to Gidor are documented in this file.

## v2.0 (60)
- **Renamed entire app to Gidor** across UI, launcher resources, themes, release artifacts, documentation, and privacy policy (keeping `applicationId "kittoku.osc"` unchanged for seamless upgrades and Firebase compatibility).
- **New brand identity & visuals**: Generated a modern geometric G-shield logo and adaptive/round launcher icons for all densities, plus custom hero and global multi-device banners for the Pro screen.
- **License Key & Subscription System v2**:
  - Replaced legacy guest checkout with production-grade `GDR-XXXX-XXXX-XXXX-XXXX` license keys (stored server-side strictly as SHA-256 hashes; no sign-in or email required).
  - Updated EUR Pro plans with discount callouts and unlimited traffic: **3 Months (€0.99, 67% OFF)**, **6 Months (€1.99, 67% OFF, POPULAR)**, and **12 Months (€3.99, 66% OFF, BEST VALUE)**.
  - Added server-enforced **10-device limit**, active device management/removal, license renewal/extension, and optional Google Sign-In backup.
  - Added floating-rate EUR checkout (`is_fixed_rate: false`, `is_fee_paid_by_user: false`) to lower payment minimums, plus live **Available Cryptos per Plan** filtering showing eligible coin counts and minimum EUR amounts.
- **GitHub Releases Version Checker**: Updated the top-left menu **Version** submenu to check `panahdaud/Gidor` releases on GitHub, display installed vs latest version, show changelogs for new/recent releases, and provide Download APK / Release Page actions (browser-based zero-permission flow).
- **Security hardening**: Restricted `network_security_config.xml` to HTTPS and system CAs, strictly enforced `https://` for billing/release links, redacted user email addresses from Firestore error logs, added idempotent IPN handling, and sanitized backend 500 responses.

## v1.12 (59)
- Added full **pay-without-signing-in** guest crypto checkout on the Pro tab using a locally generated **Recovery Key** (`gdr_...`) so users can purchase 3-month or 12-month Pro immediately with any NOWPayments cryptocurrency.
- Added secure hashed guest session handling (`X-Guest-Key` → SHA-256 `guestId`), `/v1/guest/status` (with 10-device tracking), `/v1/guest/claim` (optional Google account linking), and guest IPN activation in `/backend/nowpayments-worker.js` without weakening Firestore client security rules.
- Added **Restore Key** and signed-in **Link Key** bottom sheets so guest subscriptions can be restored after reinstall, shared across up to 10 devices, or transferred to a Google account anytime.

## v1.11 (58)
- Removed `NOWPAYMENTS_API_KEY` and direct client-side payment calls from the Android app (`NowPaymentsService.kt`, `SubscriptionModels.kt`, `SubscriptionScreen.kt`, `.env.example`); all crypto payment requests route exclusively through the authenticated `https://billing.gidor.co` backend.
- Removed the literal Firebase Web API key from `backend/README.md` and ignored `app/google-services.json` and `.kotlin/` in `.gitignore` so keys are never pushed to GitHub (restored securely via the `GOOGLE_SERVICES_JSON` GitHub Actions secret during release builds).

## v1.10 (57)
- Removed the Mondiad banner ad from the Connect screen, deleted `MondiadBanner.kt`, and removed the `com.mndiad:android-sdk` dependency (which also eliminates the emulator WebView/Chromium logs and renderer crash).

## v1.9 (56)
- Added `onRelease` cleanup for the Mondiad `BannerView` (`MondiadBanner.kt`) to clear callbacks and properly destroy embedded WebViews when leaving the Connect screen, reducing stale Chromium renderer process crashes.

## v1.8 (55)
- Removed `QUERY_ALL_PACKAGES` permission from `AndroidManifest.xml` to resolve the Android Lint error and rely on the existing `<queries>` launcher declaration.
- Handled `NoCredentialException` cleanly in Google Sign-In (`GoogleAuthHelper.kt`) with a clear prompt when no Google account is present on the device.
- Surfaced cryptocurrency loading errors inline on the Pro subscription screen so gateway failures are visible right away.

## v1.7 (54)
- Fixed NOWPayments minimum-amount quote lookup by passing the required `currency_to` parameter and tightening quote timeouts so coin estimates return promptly.
- Added a safe `/health` configuration check endpoint and improved timeout/fallback handling in `/backend/nowpayments-worker.js`.

## v1.6 (53)
- Added **Gidor Pro** subscription screen with hero banner, **3-Month ($0.99)** and **12-Month ($2.99)** plans, unlimited VPN traffic policy dialog (`?` icon), and up to **10 synced devices**.
- Integrated **Firebase Firestore** (user accounts, orders, registered devices) with hardened security rules (`firestore.rules`) and **Google Sign-In** via Jetpack Credential Manager.
- Integrated **NOWPayments** crypto gateway supporting all live cryptocurrencies, minimum-amount quotes, hosted invoices, direct deposit addresses, and live payment status polling.
- Added production-ready **Cloudflare Worker backend** (`/backend/nowpayments-worker.js`) verifying HMAC-SHA512 IPN webhooks server-side so merchant keys never ship in the APK.

## v1.5 (52)
- Added Release APK build status badge for `panahdaud/Gidor` to `README.md`.
- Rewrote `README.md` with full documentation of current features, architecture, automated GitHub Releases, and build instructions.
- Replaced legacy images and screenshots with updated v1.5 app previews in `images/`.

## v1.4 (51)
- Added a light/dark theme toggle on the Connect screen and a System/Light/Dark picker in Settings with synced system bars.
- Added automatic fallback to the next available server when a connection attempt fails (up to 3 retries).
- Hidden server hostnames, IP addresses, and ports in the Servers tab to match the Connect screen.
- Automatically selects a random JP/KR server after Reset Settings while preserving your theme preference.
- Enabled Mondiad banner demo mode temporarily to verify the bottom banner layout.
- Unified app display version with `app/build.gradle` (`BuildConfig.VERSION_NAME`) and added automated GitHub Release workflow (`.github/workflows/release.yml`).

## v1.3 (50)
- Added hamburger menu with Privacy Policy, Terms, FAQ, 10 How-To guides, Limits, Features, Warranties, Contact (`gidor.co` / `info@gidor.co`), About, and Version update checker.
- Added Try Next Server button, public exit IP display, live TX/RX rate, speed test, and compact auto-scrolling Live Activity log with scrollbar.
- Hidden DNS server on Connect screen, Profiles tab/shortcut, and Port Number in Settings; added Reset Settings section.
- Added Mondiad bottom banner ad on the Connect screen.
