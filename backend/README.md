# Gidor NOWPayments Billing Backend (Cloudflare Worker)

This Worker keeps your **NOWPayments API key**, **IPN Secret Key**, and **Firebase Service Account** off the Android APK while verifying every blockchain payment callback via **HMAC-SHA512** before activating Pro subscriptions in Firestore.

## 1. Deploy to Cloudflare Workers

Add these **Secrets** (encrypted) in **Cloudflare Dashboard → Worker → Settings → Variables and Secrets** (or via `wrangler secret put <NAME>`):
- `NOWPAYMENTS_API_KEY`
- `NOWPAYMENTS_IPN_SECRET`
- `FIREBASE_SERVICE_ACCOUNT` (JSON from Firebase Console → Project Settings → Service accounts → Generate new private key)

Add these **Variables** (non-secret):
- `FIREBASE_WEB_API_KEY`: `AIzaSyCfz55yw6p4K2IiKrpVdC1GpH-ZHf9cYIU`
- `FIREBASE_PROJECT_ID`: `gen-lang-client-0875761337`
- `FIRESTORE_DATABASE_ID`: `ai-studio-android-ossp-1efcbd36-73d6-4057-aba2-028adb5ac106`
- `PUBLIC_WORKER_BASE_URL`: `https://billing.gidor.co`

Deploy via Wrangler or paste `nowpayments-worker.js` directly in the Cloudflare editor, then visit:

```
https://billing.gidor.co/health
```

Every flag under `"configured"` should be `true` (only boolean flags are returned, never secret values).

## 2. Configure the Android App

In **AI Studio → Secrets** (or your CI build environment), set:

```properties
GIDOR_BILLING_BASE_URL=https://billing.gidor.co
```

Leave `NOWPAYMENTS_API_KEY` unset/empty in production Android builds so no merchant keys ever ship inside the APK.

## 3. Security Guarantees

- Prices (`$0.99` for 3 months / `$2.99` for 12 months) are strictly computed server-side from `plan_id`.
- User endpoints verify the caller's Firebase ID token (`Authorization: Bearer <token>`).
- `/v1/ipn` validates `x-nowpayments-sig` using constant-time **HMAC-SHA512** over recursively sorted JSON before updating Firestore.
- Client Firestore rules block users from modifying `planId`, `subscriptionStatus`, `deviceLimit`, `subscriptionExpiresAt`, or setting order status to `finished`.
