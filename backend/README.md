# Gidor NOWPayments Billing Backend (Cloudflare Worker)

This Worker keeps your **NOWPayments API key**, **IPN Secret Key**, and **Firebase Service Account** off the Android APK while verifying every blockchain payment callback via **HMAC-SHA512** before activating Pro subscriptions in Firestore.

## 1. Deploy to Cloudflare Workers

```bash
cd backend
npm install -g wrangler
wrangler login
wrangler secret put NOWPAYMENTS_API_KEY
wrangler secret put NOWPAYMENTS_IPN_SECRET
wrangler secret put FIREBASE_WEB_API_KEY
wrangler secret put FIREBASE_SERVICE_ACCOUNT
wrangler deploy
```

Set `PUBLIC_WORKER_BASE_URL` in `wrangler.toml` to your deployed URL (for example `https://billing.gidor.co`).

## 2. Configure the Android App

In **AI Studio → Secrets** (or your CI build environment), set:

```properties
GIDOR_BILLING_BASE_URL=https://billing.gidor.co
```

Leave `NOWPAYMENTS_API_KEY` empty in production Android builds so no merchant keys ever ship inside the APK.

## 3. Security Guarantees

- Prices (`$0.99` for 3 months / `$2.99` for 12 months) are strictly computed server-side from `plan_id`.
- User endpoints verify the caller's Firebase ID token (`Authorization: Bearer <token>`).
- `/v1/ipn` validates `x-nowpayments-sig` using constant-time **HMAC-SHA512** over recursively sorted JSON before updating Firestore.
- Client Firestore rules block users from modifying `planId`, `subscriptionStatus`, `deviceLimit`, `subscriptionExpiresAt`, or setting order status to `finished`.
