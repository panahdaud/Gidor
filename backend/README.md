# Gidor License Key & Billing Backend (Cloudflare Worker)

Production-grade Cloudflare Worker for **Gidor** (`https://billing.gidor.co`) powering:
- **EUR Pro Plans**: `pro_3m` (€0.99 / 90 days), `pro_6m` (€1.99 / 180 days), `pro_12m` (€3.99 / 365 days)
- **Zero-account License Keys** (`GDR-XXXX-XXXX-XXXX-XXXX`, stored **only as SHA-256 hashes** in Firestore under `license_keys/{keyHash}`)
- **Live minimum-payment filtering** (`/v1/available-cryptos`) using floating-rate NOWPayments calls (`is_fixed_rate: false`, `is_fee_paid_by_user: false`) for the lowest possible minimums
- **Server-enforced 10-device limit** with remote device removal
- **Optional Google Sign-In linking** (`/v1/license/link`)
- **Admin key issue/revoke routes** (disabled unless `ADMIN_API_SECRET` is configured)

## 1. Cloudflare Secrets & Variables

**Secrets** (encrypted — Cloudflare Dashboard → Worker → Settings → Variables and Secrets):
- `NOWPAYMENTS_API_KEY`
- `NOWPAYMENTS_IPN_SECRET`
- `FIREBASE_SERVICE_ACCOUNT` (service account JSON with Firestore write access)
- `ADMIN_API_SECRET` *(optional — 32+ random chars to enable `/v1/admin/license/issue` and `/revoke`)*

**Variables**:
- `FIREBASE_WEB_API_KEY`: `<Browser key (auto created by Firebase) from Google Cloud Console>`
- `FIREBASE_PROJECT_ID`: `gen-lang-client-0875761337`
- `FIRESTORE_DATABASE_ID`: `ai-studio-android-ossp-1efcbd36-73d6-4057-aba2-028adb5ac106`
- `PUBLIC_WORKER_BASE_URL`: `https://billing.gidor.co`

Deploy `nowpayments-worker.js`, then verify `https://billing.gidor.co/health` returns `"version": "2.0"` and `true` for each configured flag.

## 2. Android App Config

Only the public Worker URL lives in `.env.example` / AI Studio Secrets:
```properties
GIDOR_BILLING_BASE_URL=https://billing.gidor.co
```
No merchant API keys or secrets ever ship inside the APK.

## 3. Security Guarantees

- Prices (`€0.99`, `€1.99`, `€3.99`) and license durations (`90`, `180`, `365` days) are enforced strictly server-side.
- `/v1/ipn` verifies `x-nowpayments-sig` via constant-time **HMAC-SHA512** over sorted JSON, checks `price_currency == "eur"` and minimum price, and skips already-fulfilled orders (idempotent).
- Only SHA-256 hashes of license keys are persisted in `license_keys/{hash}`. One-time delivery keys on `checkout_orders` are wiped immediately after retrieval.
- `firestore.rules` blocks direct client access to `license_keys/**` and `checkout_orders/**`.
