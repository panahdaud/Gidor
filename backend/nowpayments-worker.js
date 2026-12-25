/**
 * Production-ready Cloudflare Worker backend for Gidor NOWPayments Subscriptions.
 *
 * Keeps NOWPAYMENTS_API_KEY and NOWPAYMENTS_IPN_SECRET strictly server-side,
 * verifies Firebase ID tokens on user endpoints, and validates HMAC-SHA512 IPN
 * webhook signatures before activating Pro subscriptions in Firestore.
 *
 * Required Worker Secrets / Variables (Cloudflare Dashboard → Settings → Variables and Secrets):
 *   - NOWPAYMENTS_API_KEY        (Secret)
 *   - NOWPAYMENTS_IPN_SECRET     (Secret)
 *   - FIREBASE_SERVICE_ACCOUNT   (Secret: JSON of a Google Cloud service account with Firestore write access)
 *   - FIREBASE_WEB_API_KEY       (Variable: public Firebase Web API key from app/google-services.json)
 *   - FIREBASE_PROJECT_ID        (Variable: gen-lang-client-0875761337)
 *   - FIRESTORE_DATABASE_ID      (Variable: ai-studio-android-ossp-1efcbd36-73d6-4057-aba2-028adb5ac106)
 *   - PUBLIC_WORKER_BASE_URL     (Variable: https://billing.gidor.co)
 */

const NOWPAYMENTS_API = "https://api.nowpayments.io/v1";

const PLANS = {
  pro_3m: {
    id: "pro_3m",
    title: "Gidor Pro · 3 Months",
    priceUsd: 0.99,
    durationDays: 90,
    deviceLimit: 10,
  },
  pro_12m: {
    id: "pro_12m",
    title: "Gidor Pro · 12 Months",
    priceUsd: 2.99,
    durationDays: 365,
    deviceLimit: 10,
  },
};

function jsonResponse(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "no-store",
    },
  });
}

function sortKeysRecursively(value) {
  if (Array.isArray(value)) {
    return value.map(sortKeysRecursively);
  }
  if (value !== null && typeof value === "object") {
    return Object.keys(value)
      .sort()
      .reduce((acc, key) => {
        acc[key] = sortKeysRecursively(value[key]);
        return acc;
      }, {});
  }
  return value;
}

function timingSafeEqualHex(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const x = a.trim().toLowerCase();
  const y = b.trim().toLowerCase();
  if (x.length !== y.length || x.length === 0) return false;
  let diff = 0;
  for (let i = 0; i < x.length; i++) {
    diff |= x.charCodeAt(i) ^ y.charCodeAt(i);
  }
  return diff === 0;
}

async function verifyIpnSignature(bodyObj, receivedSig, ipnSecret) {
  if (!receivedSig || !ipnSecret) return false;
  const canonicalJson = JSON.stringify(sortKeysRecursively(bodyObj));
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(ipnSecret),
    { name: "HMAC", hash: "SHA-512" },
    false,
    ["sign"]
  );
  const sigBuf = await crypto.subtle.sign("HMAC", key, enc.encode(canonicalJson));
  const computedHex = [...new Uint8Array(sigBuf)]
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
  return timingSafeEqualHex(receivedSig, computedHex);
}

async function verifyFirebaseIdToken(request, env) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) return null;
  const idToken = authHeader.slice(7).trim();
  if (!idToken) return null;
  if (!env.FIREBASE_WEB_API_KEY) {
    throw new Error("FIREBASE_WEB_API_KEY is not configured on this Worker");
  }

  // Verify via Google Identity Toolkit public accounts lookup (safe on Workers runtime)
  const res = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(env.FIREBASE_WEB_API_KEY)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ idToken }),
      signal: AbortSignal.timeout(8000),
    }
  );
  if (!res.ok) return null;
  const json = await res.json();
  const user = json.users && json.users[0];
  if (!user || !user.localId) return null;
  return { uid: user.localId, email: user.email || "" };
}

async function getServiceAccountAccessToken(serviceAccountJson) {
  const sa = JSON.parse(serviceAccountJson);
  const now = Math.floor(Date.now() / 1000);
  const header = btoa(JSON.stringify({ alg: "RS256", typ: "JWT" }))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");
  const payload = btoa(
    JSON.stringify({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/datastore",
      aud: "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600,
    })
  )
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");

  const pemContents = sa.private_key
    .replace(/-----BEGIN PRIVATE KEY-----/, "")
    .replace(/-----END PRIVATE KEY-----/, "")
    .replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pemContents), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    "pkcs8",
    der.buffer,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const unsigned = `${header}.${payload}`;
  const sig = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(unsigned)
  );
  const sigB64 = btoa(String.fromCharCode(...new Uint8Array(sig)))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");

  const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${unsigned}.${sigB64}`,
  });
  if (!tokenRes.ok) {
    throw new Error(`Service account token failed: ${tokenRes.status}`);
  }
  const tokenJson = await tokenRes.json();
  return tokenJson.access_token;
}

async function activateSubscriptionInFirestore(env, uid, orderId, plan, paymentPayload) {
  const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
  const baseDoc = `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/${env.FIRESTORE_DATABASE_ID}/documents`;
  const nowIso = new Date().toISOString();
  const expiresAtIso = new Date(
    Date.now() + plan.durationDays * 24 * 60 * 60 * 1000
  ).toISOString();

  // 1. Update order document status
  await fetch(
    `${baseDoc}/users/${encodeURIComponent(uid)}/orders/${encodeURIComponent(orderId)}?updateMask.fieldPaths=paymentStatus&updateMask.fieldPaths=paymentId&updateMask.fieldPaths=payAmount&updateMask.fieldPaths=updatedAt`,
    {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        fields: {
          paymentStatus: { stringValue: String(paymentPayload.payment_status || "finished") },
          paymentId: { stringValue: String(paymentPayload.payment_id || "") },
          payAmount: { doubleValue: Number(paymentPayload.pay_amount || 0) },
          updatedAt: { timestampValue: nowIso },
        },
      }),
    }
  );

  // 2. Activate Pro plan & 10-device allowance on user profile when finished
  if (paymentPayload.payment_status === "finished") {
    await fetch(
      `${baseDoc}/users/${encodeURIComponent(uid)}?updateMask.fieldPaths=planId&updateMask.fieldPaths=subscriptionStatus&updateMask.fieldPaths=deviceLimit&updateMask.fieldPaths=subscriptionExpiresAt&updateMask.fieldPaths=updatedAt`,
      {
        method: "PATCH",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          fields: {
            planId: { stringValue: plan.id },
            subscriptionStatus: { stringValue: "active" },
            deviceLimit: { integerValue: String(plan.deviceLimit) },
            subscriptionExpiresAt: { timestampValue: expiresAtIso },
            updatedAt: { timestampValue: nowIso },
          },
        }),
      }
    );
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;
    const workerBase = (env.PUBLIC_WORKER_BASE_URL || url.origin).replace(/\/+$/, "");

    try {
      // Public: Health / configuration checklist (booleans only, never exposes secret values)
      if (request.method === "GET" && (path === "/" || path === "/health")) {
        return jsonResponse({
          ok: true,
          service: "gidor-billing",
          configured: {
            nowpaymentsApiKey: Boolean(env.NOWPAYMENTS_API_KEY),
            nowpaymentsIpnSecret: Boolean(env.NOWPAYMENTS_IPN_SECRET),
            firebaseWebApiKey: Boolean(env.FIREBASE_WEB_API_KEY),
            firebaseServiceAccount: Boolean(env.FIREBASE_SERVICE_ACCOUNT),
            firebaseProjectId: Boolean(env.FIREBASE_PROJECT_ID),
            firestoreDatabaseId: Boolean(env.FIRESTORE_DATABASE_ID),
            publicWorkerBaseUrl: Boolean(env.PUBLIC_WORKER_BASE_URL),
          },
        });
      }

      // Public: Fetch all supported crypto currencies from NOWPayments
      if (request.method === "GET" && path === "/v1/currencies") {
        const res = await fetch(`${NOWPAYMENTS_API}/full-currencies`, {
          headers: { "x-api-key": env.NOWPAYMENTS_API_KEY },
          signal: AbortSignal.timeout(8000),
        });
        const data = await res.json();
        return jsonResponse(data, res.status);
      }

      // Public: Check min payment amount & estimate for a coin + plan
      if (request.method === "GET" && path === "/v1/quote") {
        const planId = url.searchParams.get("plan_id") || "pro_12m";
        const payCurrency = (url.searchParams.get("currency") || "usdttrc20").toLowerCase();
        const plan = PLANS[planId];
        if (!plan) return jsonResponse({ error: "Invalid plan_id" }, 400);

        const encodedCurrency = encodeURIComponent(payCurrency);
        const [estSettled, minSettled] = await Promise.allSettled([
          fetch(
            `${NOWPAYMENTS_API}/estimate?amount=${plan.priceUsd}&currency_from=usd&currency_to=${encodedCurrency}`,
            {
              headers: { "x-api-key": env.NOWPAYMENTS_API_KEY },
              signal: AbortSignal.timeout(5000),
            }
          ).then((r) => (r.ok ? r.json() : null)),
          fetch(
            `${NOWPAYMENTS_API}/min-amount?currency_from=${encodedCurrency}&currency_to=${encodedCurrency}&fiat_equivalent=usd`,
            {
              headers: { "x-api-key": env.NOWPAYMENTS_API_KEY },
              signal: AbortSignal.timeout(5000),
            }
          ).then((r) => (r.ok ? r.json() : null)),
        ]);

        const estimate = estSettled.status === "fulfilled" ? estSettled.value : null;
        const minAmount = minSettled.status === "fulfilled" ? minSettled.value : null;
        return jsonResponse({ plan, estimate, minAmount });
      }

      // Authenticated: Create hosted NOWPayments invoice
      if (request.method === "POST" && path === "/v1/invoice") {
        const user = await verifyFirebaseIdToken(request, env);
        if (!user) return jsonResponse({ error: "Unauthorized" }, 401);

        const body = await request.json();
        const plan = PLANS[body.plan_id];
        if (!plan) return jsonResponse({ error: "Invalid plan_id" }, 400);

        const payCurrency = body.pay_currency
          ? String(body.pay_currency).toLowerCase()
          : undefined;
        const orderId = `${user.uid}_${plan.id}_${Date.now()}`;

        const payload = {
          price_amount: plan.priceUsd,
          price_currency: "usd",
          order_id: orderId,
          order_description: `${plan.title} - Unlimited Traffic (10 Devices)`,
          ipn_callback_url: `${workerBase}/v1/ipn`,
          success_url: `https://gidor.co/payment-success`,
          cancel_url: `https://gidor.co/payment-cancelled`,
        };
        if (payCurrency) payload.pay_currency = payCurrency;

        const res = await fetch(`${NOWPAYMENTS_API}/invoice`, {
          method: "POST",
          headers: {
            "x-api-key": env.NOWPAYMENTS_API_KEY,
            "Content-Type": "application/json",
          },
          body: JSON.stringify(payload),
        });
        const data = await res.json();
        return jsonResponse({ ...data, order_id: orderId, plan_id: plan.id }, res.status);
      }

      // Authenticated: Create direct crypto payment address
      if (request.method === "POST" && path === "/v1/payment") {
        const user = await verifyFirebaseIdToken(request, env);
        if (!user) return jsonResponse({ error: "Unauthorized" }, 401);

        const body = await request.json();
        const plan = PLANS[body.plan_id];
        if (!plan) return jsonResponse({ error: "Invalid plan_id" }, 400);
        const payCurrency = String(body.pay_currency || "").toLowerCase();
        if (!payCurrency) return jsonResponse({ error: "pay_currency is required" }, 400);

        const orderId = `${user.uid}_${plan.id}_${Date.now()}`;
        const res = await fetch(`${NOWPAYMENTS_API}/payment`, {
          method: "POST",
          headers: {
            "x-api-key": env.NOWPAYMENTS_API_KEY,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            price_amount: plan.priceUsd,
            price_currency: "usd",
            pay_currency: payCurrency,
            order_id: orderId,
            order_description: `${plan.title} - Unlimited Traffic (10 Devices)`,
            ipn_callback_url: `${workerBase}/v1/ipn`,
          }),
        });
        const data = await res.json();
        return jsonResponse({ ...data, order_id: orderId, plan_id: plan.id }, res.status);
      }

      // Authenticated: Poll payment status
      if (request.method === "GET" && path.startsWith("/v1/payment/")) {
        const user = await verifyFirebaseIdToken(request, env);
        if (!user) return jsonResponse({ error: "Unauthorized" }, 401);
        const paymentId = path.slice("/v1/payment/".length).trim();
        if (!/^[a-zA-Z0-9-]+$/.test(paymentId)) {
          return jsonResponse({ error: "Invalid payment ID" }, 400);
        }
        const res = await fetch(`${NOWPAYMENTS_API}/payment/${encodeURIComponent(paymentId)}`, {
          headers: { "x-api-key": env.NOWPAYMENTS_API_KEY },
        });
        const data = await res.json();
        if (data.order_id && !String(data.order_id).startsWith(`${user.uid}_`)) {
          return jsonResponse({ error: "Forbidden" }, 403);
        }
        return jsonResponse(data, res.status);
      }

      // Webhook: NOWPayments IPN callback with HMAC-SHA512 signature check
      if (request.method === "POST" && path === "/v1/ipn") {
        const rawBody = await request.json();
        const sig = request.headers.get("x-nowpayments-sig") || "";
        const valid = await verifyIpnSignature(rawBody, sig, env.NOWPAYMENTS_IPN_SECRET);
        if (!valid) {
          return jsonResponse({ error: "Invalid IPN signature" }, 401);
        }

        const orderId = String(rawBody.order_id || "");
        const match = orderId.match(/^([^_]+)_(pro_3m|pro_12m)_[0-9]+$/);
        if (!match) {
          return jsonResponse({ error: "Malformed order_id" }, 400);
        }
        const [, uid, planId] = match;
        const plan = PLANS[planId];

        // Guard against underpayment / price tampering
        const paidUsd = Number(rawBody.price_amount || 0);
        if (paidUsd + 0.01 < plan.priceUsd) {
          return jsonResponse({ error: "Amount mismatch" }, 400);
        }

        await activateSubscriptionInFirestore(env, uid, orderId, plan, rawBody);
        return jsonResponse({ ok: true });
      }

      return jsonResponse({ error: "Not found" }, 404);
    } catch (err) {
      return jsonResponse({ error: err.message || "Internal error" }, 500);
    }
  },
};
