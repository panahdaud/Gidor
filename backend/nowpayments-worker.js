/**
 * Production-grade Cloudflare Worker backend for Gidor License Keys & Crypto Subscriptions.
 *
 * Security design:
 *  - Keeps NOWPAYMENTS_API_KEY, NOWPAYMENTS_IPN_SECRET, FIREBASE_SERVICE_ACCOUNT,
 *    and optional ADMIN_API_SECRET strictly server-side as Cloudflare Secrets.
 *  - Stores ONLY SHA-256 hashes of license keys (`license_keys/{keyHash}`).
 *  - Mints & activates licenses ONLY after constant-time HMAC-SHA512 verified IPN webhooks.
 *  - Uses idempotency checks so replayed IPN webhooks can never double-extend a plan.
 *  - Enforces the 10-device limit strictly server-side.
 *  - Uses EUR floating-rate payments (`is_fixed_rate: false`, `is_fee_paid_by_user: false`)
 *    for the lowest possible NOWPayments minimum payment thresholds.
 *  - One-time license delivery: temporary `pendingLicenseKey` is erased immediately
 *    once the buyer retrieves it using their matching `X-Checkout-Token` or Google UID.
 *  - Sanitizes internal errors so secrets or raw upstream traces never leak to clients.
 */

const NOWPAYMENTS_API = "https://api.nowpayments.io/v1";
const LICENSE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // No 0/O/1/I

const PLANS = {
  pro_3m: {
    id: "pro_3m",
    title: "Gidor Pro · 3 Months",
    priceEur: 0.99,
    durationDays: 90,
    deviceLimit: 10,
  },
  pro_6m: {
    id: "pro_6m",
    title: "Gidor Pro · 6 Months",
    priceEur: 1.99,
    durationDays: 180,
    deviceLimit: 10,
  },
  pro_12m: {
    id: "pro_12m",
    title: "Gidor Pro · 12 Months",
    priceEur: 3.99,
    durationDays: 365,
    deviceLimit: 10,
  },
};

// Curated coins ordered by typical lowest minimum payments & broad user adoption
const MIN_CHECK_COINS = [
  { code: "ltc", name: "Litecoin", network: "LTC" },
  { code: "trx", name: "TRON", network: "TRC20" },
  { code: "xlm", name: "Stellar", network: "XLM" },
  { code: "doge", name: "Dogecoin", network: "DOGE" },
  { code: "xrp", name: "Ripple", network: "XRP" },
  { code: "algo", name: "Algorand", network: "ALGO" },
  { code: "nano", name: "Nano", network: "XNO" },
  { code: "dash", name: "Dash", network: "DASH" },
  { code: "bch", name: "Bitcoin Cash", network: "BCH" },
  { code: "sol", name: "Solana", network: "SOL" },
  { code: "ton", name: "Toncoin", network: "TON" },
  { code: "ada", name: "Cardano", network: "ADA" },
  { code: "usdttrc20", name: "Tether USD", network: "TRC20" },
  { code: "usdtbsc", name: "Tether USD", network: "BSC" },
  { code: "usdtmatic", name: "Tether USD", network: "POLYGON" },
  { code: "usdtsol", name: "Tether USD", network: "SOL" },
  { code: "usdcsol", name: "USD Coin", network: "SOL" },
  { code: "usdcbsc", name: "USD Coin", network: "BSC" },
  { code: "usdcmatic", name: "USD Coin", network: "POLYGON" },
  { code: "bnbmainnet", name: "BNB", network: "BSC" },
  { code: "bnbbsc", name: "BNB", network: "BSC" },
  { code: "matic", name: "Polygon", network: "POLYGON" },
  { code: "xmr", name: "Monero", network: "XMR" },
  { code: "eth", name: "Ethereum", network: "ERC20" },
  { code: "btc", name: "Bitcoin", network: "BTC" },
  { code: "usdterc20", name: "Tether USD", network: "ERC20" },
];

// Simple in-isolate TTL cache (survives warm Worker requests)
let currenciesCache = { expiresAt: 0, data: null };
let minCatalogCache = { expiresAt: 0, data: null };

function jsonResponse(data, status = 200, cacheSeconds = 0) {
  const headers = {
    "Content-Type": "application/json",
    "X-Content-Type-Options": "nosniff",
    "Cache-Control": cacheSeconds > 0 ? `public, max-age=${cacheSeconds}` : "no-store",
  };
  return new Response(JSON.stringify(data), { status, headers });
}

function sortKeysRecursively(value) {
  if (Array.isArray(value)) return value.map(sortKeysRecursively);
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

function timingSafeEqualStr(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const x = a.trim().toLowerCase();
  const y = b.trim().toLowerCase();
  if (x.length !== y.length || x.length === 0) return false;
  let diff = 0;
  for (let i = 0; i < x.length; i++) diff |= x.charCodeAt(i) ^ y.charCodeAt(i);
  return diff === 0;
}

function timingSafeEqualExact(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  if (a.length !== b.length || a.length === 0) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function sha256Hex(input) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function normalizeLicenseKey(raw) {
  return String(raw || "")
    .trim()
    .toUpperCase()
    .replace(/\s+/g, "");
}

function isValidLicenseKeyFormat(raw) {
  const key = normalizeLicenseKey(raw);
  return /^GDR-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/.test(key);
}

function generateLicenseKey() {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  const chars = [...bytes].map((b) => LICENSE_ALPHABET[b % LICENSE_ALPHABET.length]);
  return `GDR-${chars.slice(0, 4).join("")}-${chars.slice(4, 8).join("")}-${chars.slice(8, 12).join("")}-${chars.slice(12, 16).join("")}`;
}

function makeKeyHint(key) {
  const normalized = normalizeLicenseKey(key);
  const tail = normalized.slice(-4);
  return `GDR-••••-••••-••••-${tail}`;
}

function generateRandomToken(byteLen = 24) {
  const bytes = new Uint8Array(byteLen);
  crypto.getRandomValues(bytes);
  return [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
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
  return timingSafeEqualStr(receivedSig, computedHex);
}

async function verifyFirebaseIdToken(request, env) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) return null;
  const idToken = authHeader.slice(7).trim();
  if (!idToken || idToken.length > 4096) return null;
  if (!env.FIREBASE_WEB_API_KEY) return null;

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

function verifyAdminSecret(request, env) {
  if (!env.ADMIN_API_SECRET) return false;
  const provided = (request.headers.get("X-Admin-Secret") || "").trim();
  return timingSafeEqualExact(provided, env.ADMIN_API_SECRET);
}

function firestoreBaseUrl(env) {
  return `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/${env.FIRESTORE_DATABASE_ID}/documents`;
}

function decodeFirestoreFields(fields = {}) {
  const out = {};
  for (const [k, v] of Object.entries(fields)) {
    if ("stringValue" in v) out[k] = v.stringValue;
    else if ("integerValue" in v) out[k] = Number(v.integerValue);
    else if ("doubleValue" in v) out[k] = Number(v.doubleValue);
    else if ("booleanValue" in v) out[k] = Boolean(v.booleanValue);
    else if ("timestampValue" in v) out[k] = v.timestampValue;
    else if ("nullValue" in v) out[k] = null;
  }
  return out;
}

async function getServiceAccountAccessToken(serviceAccountJson) {
  const sa = JSON.parse(serviceAccountJson);
  const now = Math.floor(Date.now() / 1000);
  const b64url = (str) => btoa(str).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = b64url(
    JSON.stringify({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/datastore",
      aud: "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600,
    })
  );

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
    signal: AbortSignal.timeout(8000),
  });
  if (!tokenRes.ok) throw new Error("AUTH_TOKEN_UNAVAILABLE");
  const tokenJson = await tokenRes.json();
  return tokenJson.access_token;
}

async function fsPatch(baseDoc, docPath, fields, mask, accessToken) {
  const query = mask && mask.length
    ? `?${mask.map((m) => `updateMask.fieldPaths=${encodeURIComponent(m)}`).join("&")}`
    : "";
  const res = await fetch(`${baseDoc}/${docPath}${query}`, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ fields }),
    signal: AbortSignal.timeout(8000),
  });
  return res;
}

async function fsGet(baseDoc, docPath, accessToken) {
  const res = await fetch(`${baseDoc}/${docPath}`, {
    headers: { Authorization: `Bearer ${accessToken}` },
    signal: AbortSignal.timeout(8000),
  });
  if (!res.ok) return null;
  const json = await res.json();
  return decodeFirestoreFields(json.fields);
}

async function fsList(baseDoc, colPath, accessToken, pageSize = 20) {
  const res = await fetch(`${baseDoc}/${colPath}?pageSize=${pageSize}`, {
    headers: { Authorization: `Bearer ${accessToken}` },
    signal: AbortSignal.timeout(8000),
  });
  if (!res.ok) return [];
  const json = await res.json();
  return (json.documents || []).map((d) => ({
    id: String(d.name || "").split("/").pop(),
    ...decodeFirestoreFields(d.fields),
  }));
}

async function fsDelete(baseDoc, docPath, accessToken) {
  const res = await fetch(`${baseDoc}/${docPath}`, {
    method: "DELETE",
    headers: { Authorization: `Bearer ${accessToken}` },
    signal: AbortSignal.timeout(8000),
  });
  return res.ok;
}

async function fetchFullCurrenciesCached(env) {
  if (currenciesCache.data && Date.now() < currenciesCache.expiresAt) {
    return currenciesCache.data;
  }
  const res = await fetch(`${NOWPAYMENTS_API}/full-currencies`, {
    headers: { "x-api-key": env.NOWPAYMENTS_API_KEY },
    signal: AbortSignal.timeout(8000),
  });
  if (!res.ok) throw new Error("UPSTREAM_CURRENCIES_FAILED");
  const raw = await res.json();
  const list = Array.isArray(raw.currencies) ? raw.currencies.filter((c) => c && c.enable !== false) : [];
  const payload = { currencies: list };
  currenciesCache = { expiresAt: Date.now() + 10 * 60 * 1000, data: payload };
  return payload;
}

async function fetchMinEurForCoin(code, env) {
  const enc = encodeURIComponent(code);
  const res = await fetch(
    `${NOWPAYMENTS_API}/min-amount?currency_from=${enc}&currency_to=${enc}&fiat_equivalent=eur&is_fee_paid_by_user=false`,
    {
      headers: { "x-api-key": env.NOWPAYMENTS_API_KEY },
      signal: AbortSignal.timeout(4500),
    }
  );
  if (!res.ok) return null;
  const data = await res.json();
  const minEur = Number(data.fiat_equivalent);
  const minCrypto = Number(data.min_amount);
  if (!Number.isFinite(minEur) || minEur < 0) return null;
  return {
    minEur: Math.round(minEur * 100) / 100,
    minCrypto: Number.isFinite(minCrypto) ? minCrypto : null,
  };
}

async function buildAvailableCryptosCatalog(env) {
  if (minCatalogCache.data && Date.now() < minCatalogCache.expiresAt) {
    return minCatalogCache.data;
  }
  const fullData = await fetchFullCurrenciesCached(env).catch(() => ({ currencies: [] }));
  const enabledMap = new Map(
    (fullData.currencies || []).map((c) => [String(c.code || "").toLowerCase(), c])
  );

  // Only query coins that are enabled on this NOWPayments merchant account
  const candidates = MIN_CHECK_COINS.filter(
    (c) => enabledMap.size === 0 || enabledMap.has(c.code)
  );

  // Check in parallel batches of 8 to respect Worker connection limits & speed
  const checked = [];
  for (let i = 0; i < candidates.length; i += 8) {
    const batch = candidates.slice(i, i + 8);
    const settled = await Promise.allSettled(
      batch.map(async (c) => {
        const minInfo = await fetchMinEurForCoin(c.code, env);
        if (!minInfo) return null;
        const meta = enabledMap.get(c.code);
        const eligiblePlans = Object.values(PLANS)
          .filter((p) => p.priceEur + 0.01 >= minInfo.minEur)
          .map((p) => p.id);
        return {
          code: c.code,
          name: (meta && meta.name) || c.name,
          network: (meta && meta.network) || c.network,
          minEur: minInfo.minEur,
          minCrypto: minInfo.minCrypto,
          eligiblePlans,
        };
      })
    );
    for (const item of settled) {
      if (item.status === "fulfilled" && item.value) checked.push(item.value);
    }
  }

  checked.sort((a, b) => a.minEur - b.minEur || a.code.localeCompare(b.code));
  const result = {
    plans: Object.values(PLANS),
    coins: checked,
    checkedAt: new Date().toISOString(),
  };
  if (checked.length > 0) {
    minCatalogCache = { expiresAt: Date.now() + 10 * 60 * 1000, data: result };
  }
  return result;
}

async function createCheckoutOrderRecord(env, orderRecord) {
  const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
  const baseDoc = firestoreBaseUrl(env);
  const nowIso = new Date().toISOString();
  const fields = {
    orderId: { stringValue: String(orderRecord.orderId) },
    planId: { stringValue: String(orderRecord.planId) },
    priceAmount: { doubleValue: Number(orderRecord.priceEur) },
    priceCurrency: { stringValue: "eur" },
    payCurrency: { stringValue: String(orderRecord.payCurrency || "any") },
    paymentStatus: { stringValue: String(orderRecord.paymentStatus || "waiting") },
    fulfilled: { booleanValue: false },
    createdAt: { timestampValue: nowIso },
    updatedAt: { timestampValue: nowIso },
  };
  if (orderRecord.checkoutTokenHash) {
    fields.checkoutTokenHash = { stringValue: String(orderRecord.checkoutTokenHash) };
  }
  if (orderRecord.userUid) {
    fields.userUid = { stringValue: String(orderRecord.userUid) };
  }
  if (orderRecord.renewKeyHash) {
    fields.renewKeyHash = { stringValue: String(orderRecord.renewKeyHash) };
  }
  if (orderRecord.paymentId) fields.paymentId = { stringValue: String(orderRecord.paymentId) };
  if (orderRecord.invoiceUrl) fields.invoiceUrl = { stringValue: String(orderRecord.invoiceUrl) };
  if (orderRecord.payAddress) fields.payAddress = { stringValue: String(orderRecord.payAddress) };
  if (orderRecord.payAmount != null && Number.isFinite(Number(orderRecord.payAmount))) {
    fields.payAmount = { doubleValue: Number(orderRecord.payAmount) };
  }
  await fsPatch(baseDoc, `checkout_orders/${encodeURIComponent(orderRecord.orderId)}`, fields, null, accessToken);
}

async function fulfillOrderOnVerifiedIpn(env, orderId, plan, paymentPayload) {
  const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
  const baseDoc = firestoreBaseUrl(env);
  const nowMs = Date.now();
  const nowIso = new Date(nowMs).toISOString();
  const status = String(paymentPayload.payment_status || "waiting").toLowerCase();

  const order = await fsGet(baseDoc, `checkout_orders/${encodeURIComponent(orderId)}`, accessToken);

  // Update order status always
  const orderPatchFields = {
    paymentStatus: { stringValue: status },
    paymentId: { stringValue: String(paymentPayload.payment_id || (order && order.paymentId) || "") },
    payAmount: { doubleValue: Number(paymentPayload.pay_amount || (order && order.payAmount) || 0) },
    updatedAt: { timestampValue: nowIso },
  };
  const orderPatchMask = ["paymentStatus", "paymentId", "payAmount", "updatedAt"];

  if (status !== "finished") {
    await fsPatch(baseDoc, `checkout_orders/${encodeURIComponent(orderId)}`, orderPatchFields, orderPatchMask, accessToken);
    return { status, idempotent: false };
  }

  // Idempotency guard: never double-mint or double-extend an already fulfilled order
  if (order && order.fulfilled === true) {
    return { status: "finished", idempotent: true };
  }

  // Determine license key (renew existing key or mint brand-new GDR key)
  let targetKeyHash = order && order.renewKeyHash ? String(order.renewKeyHash) : "";
  let issuedPlaintextKey = null;
  let keyHint = "";
  let baseExpiryMs = nowMs;

  if (targetKeyHash) {
    const existingKey = await fsGet(baseDoc, `license_keys/${encodeURIComponent(targetKeyHash)}`, accessToken);
    if (existingKey && existingKey.expiresAt) {
      const prevExp = new Date(existingKey.expiresAt).getTime();
      if (Number.isFinite(prevExp) && prevExp > nowMs) baseExpiryMs = prevExp;
      keyHint = String(existingKey.keyHint || "");
    } else {
      targetKeyHash = ""; // fallback to issuing a new key if target missing
    }
  }

  if (!targetKeyHash) {
    issuedPlaintextKey = generateLicenseKey();
    targetKeyHash = await sha256Hex(issuedPlaintextKey);
    keyHint = makeKeyHint(issuedPlaintextKey);
  }

  const newExpiresAtIso = new Date(baseExpiryMs + plan.durationDays * 24 * 60 * 60 * 1000).toISOString();

  // Save hashed license document (plaintext key NEVER stored in license_keys!)
  const licenseFields = {
    keyHash: { stringValue: targetKeyHash },
    keyHint: { stringValue: keyHint },
    planId: { stringValue: plan.id },
    status: { stringValue: "active" },
    deviceLimit: { integerValue: String(plan.deviceLimit) },
    lastOrderId: { stringValue: orderId },
    expiresAt: { timestampValue: newExpiresAtIso },
    updatedAt: { timestampValue: nowIso },
  };
  const licenseMask = ["keyHash", "keyHint", "planId", "status", "deviceLimit", "lastOrderId", "expiresAt", "updatedAt"];
  if (issuedPlaintextKey) {
    licenseFields.issuedAt = { timestampValue: nowIso };
    licenseMask.push("issuedAt");
  }
  if (order && order.userUid) {
    licenseFields.claimedByUid = { stringValue: String(order.userUid) };
    licenseMask.push("claimedByUid");
  }
  await fsPatch(baseDoc, `license_keys/${encodeURIComponent(targetKeyHash)}`, licenseFields, licenseMask, accessToken);

  // Sync to signed-in Google user profile if order belongs to one
  if (order && order.userUid) {
    await fsPatch(
      baseDoc,
      `users/${encodeURIComponent(order.userUid)}`,
      {
        planId: { stringValue: plan.id },
        subscriptionStatus: { stringValue: "active" },
        deviceLimit: { integerValue: String(plan.deviceLimit) },
        subscriptionExpiresAt: { timestampValue: newExpiresAtIso },
        updatedAt: { timestampValue: nowIso },
      },
      ["planId", "subscriptionStatus", "deviceLimit", "subscriptionExpiresAt", "updatedAt"],
      accessToken
    ).catch(() => {});
  }

  // Mark order fulfilled & stash one-time delivery key (erased immediately on retrieval!)
  orderPatchFields.fulfilled = { booleanValue: true };
  orderPatchFields.licenseKeyHash = { stringValue: targetKeyHash };
  orderPatchFields.keyHint = { stringValue: keyHint };
  orderPatchMask.push("fulfilled", "licenseKeyHash", "keyHint");
  if (issuedPlaintextKey) {
    orderPatchFields.pendingLicenseKey = { stringValue: issuedPlaintextKey };
    orderPatchMask.push("pendingLicenseKey");
  }
  await fsPatch(baseDoc, `checkout_orders/${encodeURIComponent(orderId)}`, orderPatchFields, orderPatchMask, accessToken);

  return { status: "finished", keyHash: targetKeyHash, expiresAt: newExpiresAtIso };
}

function isLicenseActive(doc) {
  if (!doc) return false;
  if (doc.status !== "active") return false;
  if (!doc.expiresAt) return false;
  return new Date(doc.expiresAt).getTime() > Date.now();
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;
    const workerBase = (env.PUBLIC_WORKER_BASE_URL || url.origin).replace(/\/+$/, "");

    try {
      // Public: Health / configuration booleans only (never leaks values)
      if (request.method === "GET" && (path === "/" || path === "/health")) {
        return jsonResponse({
          ok: true,
          service: "gidor-licensing",
          version: "2.0",
          configured: {
            nowpaymentsApiKey: Boolean(env.NOWPAYMENTS_API_KEY),
            nowpaymentsIpnSecret: Boolean(env.NOWPAYMENTS_IPN_SECRET),
            firebaseWebApiKey: Boolean(env.FIREBASE_WEB_API_KEY),
            firebaseServiceAccount: Boolean(env.FIREBASE_SERVICE_ACCOUNT),
            firebaseProjectId: Boolean(env.FIREBASE_PROJECT_ID),
            firestoreDatabaseId: Boolean(env.FIRESTORE_DATABASE_ID),
            publicWorkerBaseUrl: Boolean(env.PUBLIC_WORKER_BASE_URL),
            adminApiSecret: Boolean(env.ADMIN_API_SECRET),
          },
        });
      }

      // Public: Plan catalog (EUR)
      if (request.method === "GET" && path === "/v1/plans") {
        return jsonResponse({ plans: Object.values(PLANS) }, 200, 600);
      }

      // Public: Enabled crypto currencies (cached 10 min)
      if (request.method === "GET" && path === "/v1/currencies") {
        const data = await fetchFullCurrenciesCached(env);
        return jsonResponse(data, 200, 600);
      }

      // Public: Available cryptos with live EUR minimums per plan (cached 10 min)
      if (request.method === "GET" && path === "/v1/available-cryptos") {
        const catalog = await buildAvailableCryptosCatalog(env);
        return jsonResponse(catalog, 200, 600);
      }

      // Public: Quote & min payment amount in EUR for one coin + plan
      if (request.method === "GET" && path === "/v1/quote") {
        const planId = url.searchParams.get("plan_id") || "pro_12m";
        const payCurrency = (url.searchParams.get("currency") || "ltc").toLowerCase();
        const plan = PLANS[planId];
        if (!plan) return jsonResponse({ error: "Invalid plan_id" }, 400);
        if (!/^[a-z0-9]{2,24}$/.test(payCurrency)) {
          return jsonResponse({ error: "Invalid currency" }, 400);
        }

        const encoded = encodeURIComponent(payCurrency);
        const [estSettled, minSettled] = await Promise.allSettled([
          fetch(
            `${NOWPAYMENTS_API}/estimate?amount=${plan.priceEur}&currency_from=eur&currency_to=${encoded}`,
            { headers: { "x-api-key": env.NOWPAYMENTS_API_KEY }, signal: AbortSignal.timeout(5000) }
          ).then((r) => (r.ok ? r.json() : null)),
          fetch(
            `${NOWPAYMENTS_API}/min-amount?currency_from=${encoded}&currency_to=${encoded}&fiat_equivalent=eur&is_fee_paid_by_user=false`,
            { headers: { "x-api-key": env.NOWPAYMENTS_API_KEY }, signal: AbortSignal.timeout(5000) }
          ).then((r) => (r.ok ? r.json() : null)),
        ]);

        const estimate = estSettled.status === "fulfilled" ? estSettled.value : null;
        const minAmount = minSettled.status === "fulfilled" ? minSettled.value : null;
        return jsonResponse({ plan, estimate, minAmount });
      }

      // Checkout (no sign-in required!): Hosted invoice
      if (request.method === "POST" && (path === "/v1/invoice" || path === "/v1/checkout/invoice")) {
        const body = await request.json().catch(() => ({}));
        const plan = PLANS[body.plan_id];
        if (!plan) return jsonResponse({ error: "Invalid plan_id" }, 400);

        const payCurrency = body.pay_currency ? String(body.pay_currency).toLowerCase() : undefined;
        if (payCurrency && !/^[a-z0-9]{2,24}$/.test(payCurrency)) {
          return jsonResponse({ error: "Invalid pay_currency" }, 400);
        }

        const user = await verifyFirebaseIdToken(request, env).catch(() => null);
        const rawCheckoutToken = String(request.headers.get("X-Checkout-Token") || "").trim();
        const checkoutToken = /^[a-zA-Z0-9_-]{32,128}$/.test(rawCheckoutToken)
          ? rawCheckoutToken
          : generateRandomToken(24);
        const checkoutTokenHash = await sha256Hex(checkoutToken);

        const rawRenewKey = normalizeLicenseKey(request.headers.get("X-License-Key") || body.renew_license_key || "");
        const renewKeyHash = isValidLicenseKeyFormat(rawRenewKey) ? await sha256Hex(rawRenewKey) : null;

        const orderId = `ord_${plan.id}_${Date.now()}_${generateRandomToken(4)}`;
        const payload = {
          price_amount: plan.priceEur,
          price_currency: "eur",
          order_id: orderId,
          order_description: `${plan.title} - Unlimited Traffic (10 Devices)`,
          ipn_callback_url: `${workerBase}/v1/ipn`,
          success_url: "https://gidor.co/payment-success",
          cancel_url: "https://gidor.co/payment-cancelled",
          is_fixed_rate: false,
          is_fee_paid_by_user: false,
        };
        if (payCurrency) payload.pay_currency = payCurrency;

        const res = await fetch(`${NOWPAYMENTS_API}/invoice`, {
          method: "POST",
          headers: {
            "x-api-key": env.NOWPAYMENTS_API_KEY,
            "Content-Type": "application/json",
          },
          body: JSON.stringify(payload),
          signal: AbortSignal.timeout(10000),
        });
        const data = await res.json();
        if (!res.ok) {
          return jsonResponse({ error: data.message || "Unable to create invoice for this coin/plan" }, res.status);
        }

        await createCheckoutOrderRecord(env, {
          orderId,
          planId: plan.id,
          priceEur: plan.priceEur,
          payCurrency: payCurrency || "any",
          paymentId: data.id || null,
          invoiceUrl: data.invoice_url || null,
          paymentStatus: "waiting",
          checkoutTokenHash,
          userUid: user ? user.uid : null,
          renewKeyHash,
        }).catch(() => {});

        return jsonResponse({
          id: data.id || null,
          invoice_url: data.invoice_url || null,
          order_id: orderId,
          plan_id: plan.id,
          checkout_token: checkoutToken,
          price_amount: plan.priceEur,
          price_currency: "eur",
        });
      }

      // Checkout (no sign-in required!): Direct crypto payment address (lowest minimums)
      if (request.method === "POST" && (path === "/v1/payment" || path === "/v1/checkout/payment")) {
        const body = await request.json().catch(() => ({}));
        const plan = PLANS[body.plan_id];
        if (!plan) return jsonResponse({ error: "Invalid plan_id" }, 400);

        const payCurrency = String(body.pay_currency || "").toLowerCase();
        if (!/^[a-z0-9]{2,24}$/.test(payCurrency)) {
          return jsonResponse({ error: "Invalid pay_currency" }, 400);
        }

        const user = await verifyFirebaseIdToken(request, env).catch(() => null);
        const rawCheckoutToken = String(request.headers.get("X-Checkout-Token") || "").trim();
        const checkoutToken = /^[a-zA-Z0-9_-]{32,128}$/.test(rawCheckoutToken)
          ? rawCheckoutToken
          : generateRandomToken(24);
        const checkoutTokenHash = await sha256Hex(checkoutToken);

        const rawRenewKey = normalizeLicenseKey(request.headers.get("X-License-Key") || body.renew_license_key || "");
        const renewKeyHash = isValidLicenseKeyFormat(rawRenewKey) ? await sha256Hex(rawRenewKey) : null;

        const orderId = `ord_${plan.id}_${Date.now()}_${generateRandomToken(4)}`;
        const res = await fetch(`${NOWPAYMENTS_API}/payment`, {
          method: "POST",
          headers: {
            "x-api-key": env.NOWPAYMENTS_API_KEY,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            price_amount: plan.priceEur,
            price_currency: "eur",
            pay_currency: payCurrency,
            order_id: orderId,
            order_description: `${plan.title} - Unlimited Traffic (10 Devices)`,
            ipn_callback_url: `${workerBase}/v1/ipn`,
            is_fixed_rate: false,
            is_fee_paid_by_user: false,
          }),
          signal: AbortSignal.timeout(10000),
        });
        const data = await res.json();
        if (!res.ok) {
          return jsonResponse(
            { error: data.message || "Selected coin minimum exceeds this plan price. Choose a lower-minimum coin like LTC, TRX, XLM, or DOGE." },
            res.status
          );
        }

        await createCheckoutOrderRecord(env, {
          orderId,
          planId: plan.id,
          priceEur: plan.priceEur,
          payCurrency,
          payAmount: data.pay_amount,
          paymentId: data.payment_id || null,
          payAddress: data.pay_address || null,
          paymentStatus: data.payment_status || "waiting",
          checkoutTokenHash,
          userUid: user ? user.uid : null,
          renewKeyHash,
        }).catch(() => {});

        return jsonResponse({
          payment_id: data.payment_id || null,
          pay_address: data.pay_address || null,
          pay_amount: data.pay_amount,
          pay_currency: payCurrency,
          payin_extra_id: data.payin_extra_id || null,
          payment_status: data.payment_status || "waiting",
          network: data.network || null,
          order_id: orderId,
          plan_id: plan.id,
          checkout_token: checkoutToken,
          price_amount: plan.priceEur,
          price_currency: "eur",
        });
      }

      // Poll payment status (requires matching X-Checkout-Token OR Google Bearer owning the order)
      if (request.method === "GET" && path.startsWith("/v1/payment/")) {
        const paymentId = path.slice("/v1/payment/".length).trim();
        if (!/^[a-zA-Z0-9-]+$/.test(paymentId)) {
          return jsonResponse({ error: "Invalid payment ID" }, 400);
        }
        const user = await verifyFirebaseIdToken(request, env).catch(() => null);
        const rawCheckoutToken = String(request.headers.get("X-Checkout-Token") || "").trim();
        const tokenHash = rawCheckoutToken ? await sha256Hex(rawCheckoutToken) : "";
        if (!user && !tokenHash) return jsonResponse({ error: "Unauthorized" }, 401);

        const res = await fetch(`${NOWPAYMENTS_API}/payment/${encodeURIComponent(paymentId)}`, {
          headers: { "x-api-key": env.NOWPAYMENTS_API_KEY },
          signal: AbortSignal.timeout(8000),
        });
        if (!res.ok) return jsonResponse({ error: "Payment lookup failed" }, res.status);
        const data = await res.json();

        const orderId = String(data.order_id || "");
        if (orderId.startsWith("ord_")) {
          const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
          const order = await fsGet(firestoreBaseUrl(env), `checkout_orders/${encodeURIComponent(orderId)}`, accessToken);
          if (order) {
            const matchesToken = tokenHash && order.checkoutTokenHash && timingSafeEqualStr(tokenHash, order.checkoutTokenHash);
            const matchesUser = user && order.userUid && user.uid === order.userUid;
            if (!matchesToken && !matchesUser) return jsonResponse({ error: "Forbidden" }, 403);
          }
        }
        return jsonResponse({
          payment_id: data.payment_id,
          payment_status: data.payment_status,
          order_id: data.order_id,
          pay_amount: data.pay_amount,
          pay_currency: data.pay_currency,
        });
      }

      // Retrieve newly issued license key once IPN confirms payment (wipes temporary pendingLicenseKey!)
      if (request.method === "POST" && path === "/v1/order/retrieve-key") {
        const body = await request.json().catch(() => ({}));
        const orderId = String(body.order_id || "").trim();
        if (!/^ord_(pro_3m|pro_6m|pro_12m)_[0-9]+_[a-f0-9]+$/.test(orderId)) {
          return jsonResponse({ error: "Invalid order_id" }, 400);
        }

        const user = await verifyFirebaseIdToken(request, env).catch(() => null);
        const rawCheckoutToken = String(request.headers.get("X-Checkout-Token") || body.checkout_token || "").trim();
        const tokenHash = rawCheckoutToken ? await sha256Hex(rawCheckoutToken) : "";
        if (!user && !tokenHash) return jsonResponse({ error: "Unauthorized" }, 401);

        const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
        const baseDoc = firestoreBaseUrl(env);
        const order = await fsGet(baseDoc, `checkout_orders/${encodeURIComponent(orderId)}`, accessToken);
        if (!order) return jsonResponse({ error: "Order not found" }, 404);

        const matchesToken = tokenHash && order.checkoutTokenHash && timingSafeEqualStr(tokenHash, order.checkoutTokenHash);
        const matchesUser = user && order.userUid && user.uid === order.userUid;
        if (!matchesToken && !matchesUser) return jsonResponse({ error: "Forbidden" }, 403);

        const response = {
          orderId,
          planId: order.planId,
          paymentStatus: order.paymentStatus || "waiting",
          fulfilled: Boolean(order.fulfilled),
          keyHint: order.keyHint || null,
          licenseKey: order.pendingLicenseKey || null,
        };

        // Erase one-time plaintext license key immediately after successful retrieval
        if (order.pendingLicenseKey) {
          await fsPatch(
            baseDoc,
            `checkout_orders/${encodeURIComponent(orderId)}`,
            { pendingLicenseKey: { nullValue: null } },
            ["pendingLicenseKey"],
            accessToken
          ).catch(() => {});
        }
        return jsonResponse(response);
      }

      // Activate & register device on a License Key (enforces 10-device limit strictly server-side!)
      if (request.method === "POST" && path === "/v1/license/activate") {
        const body = await request.json().catch(() => ({}));
        const rawKey = normalizeLicenseKey(request.headers.get("X-License-Key") || body.licenseKey || "");
        if (!isValidLicenseKeyFormat(rawKey)) {
          return jsonResponse({ error: "Enter a valid license key (GDR-XXXX-XXXX-XXXX-XXXX)" }, 400);
        }

        const deviceId = String(body.deviceId || "").trim();
        if (!/^[a-zA-Z0-9_-]{8,64}$/.test(deviceId)) {
          return jsonResponse({ error: "Invalid device identifier" }, 400);
        }

        const keyHash = await sha256Hex(rawKey);
        const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
        const baseDoc = firestoreBaseUrl(env);

        const lic = await fsGet(baseDoc, `license_keys/${encodeURIComponent(keyHash)}`, accessToken);
        if (!lic) return jsonResponse({ error: "License key not found" }, 404);
        if (lic.status === "revoked") return jsonResponse({ error: "This license key has been revoked" }, 403);
        if (!isLicenseActive(lic)) return jsonResponse({ error: "This license key has expired" }, 403);

        const limit = Number(lic.deviceLimit || 10);
        const existingDevices = await fsList(baseDoc, `license_keys/${encodeURIComponent(keyHash)}/devices`, accessToken, 20);
        const alreadyRegistered = existingDevices.some((d) => d.id === deviceId || d.deviceId === deviceId);

        if (!alreadyRegistered && existingDevices.length >= limit) {
          return jsonResponse(
            { error: `Device limit reached (${limit}/${limit}). Remove an old device to activate this one.` },
            409
          );
        }

        const nowIso = new Date().toISOString();
        await fsPatch(
          baseDoc,
          `license_keys/${encodeURIComponent(keyHash)}/devices/${encodeURIComponent(deviceId)}`,
          {
            deviceId: { stringValue: deviceId },
            deviceName: { stringValue: String(body.deviceName || "Android Device").slice(0, 100) },
            model: { stringValue: String(body.model || "").slice(0, 120) },
            androidVersion: { stringValue: String(body.androidVersion || "").slice(0, 32) },
            lastActiveAt: { timestampValue: nowIso },
          },
          null,
          accessToken
        );

        const updatedDevices = await fsList(baseDoc, `license_keys/${encodeURIComponent(keyHash)}/devices`, accessToken, 20);
        return jsonResponse({
          active: true,
          planId: lic.planId,
          status: lic.status,
          keyHint: lic.keyHint || makeKeyHint(rawKey),
          deviceLimit: limit,
          expiresAt: lic.expiresAt || null,
          claimedByUid: lic.claimedByUid || null,
          devices: updatedDevices.map((d) => ({
            deviceId: d.deviceId || d.id,
            deviceName: d.deviceName || "Android Device",
            model: d.model || "",
            androidVersion: d.androidVersion || "",
            lastActiveAt: d.lastActiveAt || null,
          })),
        });
      }

      // Check License Key status & registered devices
      if (request.method === "GET" && path === "/v1/license/status") {
        const rawKey = normalizeLicenseKey(request.headers.get("X-License-Key") || "");
        if (!isValidLicenseKeyFormat(rawKey)) {
          return jsonResponse({ error: "Valid X-License-Key header required" }, 401);
        }

        const keyHash = await sha256Hex(rawKey);
        const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
        const baseDoc = firestoreBaseUrl(env);
        const lic = await fsGet(baseDoc, `license_keys/${encodeURIComponent(keyHash)}`, accessToken);
        if (!lic) return jsonResponse({ error: "License key not found" }, 404);

        const devices = await fsList(baseDoc, `license_keys/${encodeURIComponent(keyHash)}/devices`, accessToken, 20);
        const active = isLicenseActive(lic);
        return jsonResponse({
          active,
          planId: lic.planId || "free",
          status: active ? "active" : (lic.status === "revoked" ? "revoked" : "expired"),
          keyHint: lic.keyHint || makeKeyHint(rawKey),
          deviceLimit: Number(lic.deviceLimit || 10),
          expiresAt: lic.expiresAt || null,
          claimedByUid: lic.claimedByUid || null,
          devices: devices.map((d) => ({
            deviceId: d.deviceId || d.id,
            deviceName: d.deviceName || "Android Device",
            model: d.model || "",
            androidVersion: d.androidVersion || "",
            lastActiveAt: d.lastActiveAt || null,
          })),
        });
      }

      // Remove a registered device from a License Key (frees a slot)
      if (request.method === "DELETE" && path.startsWith("/v1/license/devices/")) {
        const rawKey = normalizeLicenseKey(request.headers.get("X-License-Key") || "");
        if (!isValidLicenseKeyFormat(rawKey)) {
          return jsonResponse({ error: "Valid X-License-Key header required" }, 401);
        }
        const deviceId = path.slice("/v1/license/devices/".length).trim();
        if (!/^[a-zA-Z0-9_-]{8,64}$/.test(deviceId)) {
          return jsonResponse({ error: "Invalid deviceId" }, 400);
        }
        const keyHash = await sha256Hex(rawKey);
        const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
        const baseDoc = firestoreBaseUrl(env);
        const lic = await fsGet(baseDoc, `license_keys/${encodeURIComponent(keyHash)}`, accessToken);
        if (!lic) return jsonResponse({ error: "License key not found" }, 404);

        await fsDelete(baseDoc, `license_keys/${encodeURIComponent(keyHash)}/devices/${encodeURIComponent(deviceId)}`, accessToken);
        return jsonResponse({ ok: true, removedDeviceId: deviceId });
      }

      // Optional: Link an active License Key to a signed-in Google account
      if (request.method === "POST" && path === "/v1/license/link") {
        const user = await verifyFirebaseIdToken(request, env);
        if (!user) return jsonResponse({ error: "Google Sign-In required" }, 401);

        const body = await request.json().catch(() => ({}));
        const rawKey = normalizeLicenseKey(request.headers.get("X-License-Key") || body.licenseKey || "");
        if (!isValidLicenseKeyFormat(rawKey)) {
          return jsonResponse({ error: "Invalid license key format" }, 400);
        }
        const keyHash = await sha256Hex(rawKey);
        const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
        const baseDoc = firestoreBaseUrl(env);
        const lic = await fsGet(baseDoc, `license_keys/${encodeURIComponent(keyHash)}`, accessToken);
        if (!lic) return jsonResponse({ error: "License key not found" }, 404);
        if (!isLicenseActive(lic)) return jsonResponse({ error: "License key is expired or revoked" }, 400);
        if (lic.claimedByUid && lic.claimedByUid !== user.uid) {
          return jsonResponse({ error: "License key is already linked to another account" }, 409);
        }

        const nowIso = new Date().toISOString();
        await fsPatch(
          baseDoc,
          `users/${encodeURIComponent(user.uid)}`,
          {
            planId: { stringValue: String(lic.planId || "pro_12m") },
            subscriptionStatus: { stringValue: "active" },
            deviceLimit: { integerValue: String(lic.deviceLimit || 10) },
            subscriptionExpiresAt: { timestampValue: String(lic.expiresAt) },
            updatedAt: { timestampValue: nowIso },
          },
          ["planId", "subscriptionStatus", "deviceLimit", "subscriptionExpiresAt", "updatedAt"],
          accessToken
        );
        await fsPatch(
          baseDoc,
          `license_keys/${encodeURIComponent(keyHash)}`,
          { claimedByUid: { stringValue: user.uid }, updatedAt: { timestampValue: nowIso } },
          ["claimedByUid", "updatedAt"],
          accessToken
        );
        return jsonResponse({ ok: true, planId: lic.planId, expiresAt: lic.expiresAt });
      }

      // Admin: Issue a license key manually (requires ADMIN_API_SECRET)
      if (request.method === "POST" && path === "/v1/admin/license/issue") {
        if (!env.ADMIN_API_SECRET) return jsonResponse({ error: "Admin endpoint disabled" }, 503);
        if (!verifyAdminSecret(request, env)) return jsonResponse({ error: "Unauthorized" }, 401);

        const body = await request.json().catch(() => ({}));
        const plan = PLANS[body.plan_id];
        if (!plan) return jsonResponse({ error: "Invalid plan_id" }, 400);

        const licenseKey = generateLicenseKey();
        const keyHash = await sha256Hex(licenseKey);
        const keyHint = makeKeyHint(licenseKey);
        const nowIso = new Date().toISOString();
        const expiresAtIso = new Date(Date.now() + plan.durationDays * 24 * 60 * 60 * 1000).toISOString();
        const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
        await fsPatch(
          firestoreBaseUrl(env),
          `license_keys/${encodeURIComponent(keyHash)}`,
          {
            keyHash: { stringValue: keyHash },
            keyHint: { stringValue: keyHint },
            planId: { stringValue: plan.id },
            status: { stringValue: "active" },
            deviceLimit: { integerValue: String(plan.deviceLimit) },
            note: { stringValue: String(body.note || "admin-issued").slice(0, 120) },
            issuedAt: { timestampValue: nowIso },
            expiresAt: { timestampValue: expiresAtIso },
            updatedAt: { timestampValue: nowIso },
          },
          null,
          accessToken
        );
        return jsonResponse({ licenseKey, keyHint, planId: plan.id, expiresAt: expiresAtIso });
      }

      // Admin: Revoke a license key (requires ADMIN_API_SECRET)
      if (request.method === "POST" && path === "/v1/admin/license/revoke") {
        if (!env.ADMIN_API_SECRET) return jsonResponse({ error: "Admin endpoint disabled" }, 503);
        if (!verifyAdminSecret(request, env)) return jsonResponse({ error: "Unauthorized" }, 401);

        const body = await request.json().catch(() => ({}));
        const rawKey = normalizeLicenseKey(body.licenseKey || "");
        if (!isValidLicenseKeyFormat(rawKey)) return jsonResponse({ error: "Invalid license key" }, 400);
        const keyHash = await sha256Hex(rawKey);
        const accessToken = await getServiceAccountAccessToken(env.FIREBASE_SERVICE_ACCOUNT);
        await fsPatch(
          firestoreBaseUrl(env),
          `license_keys/${encodeURIComponent(keyHash)}`,
          {
            status: { stringValue: "revoked" },
            updatedAt: { timestampValue: new Date().toISOString() },
          },
          ["status", "updatedAt"],
          accessToken
        );
        return jsonResponse({ ok: true, revoked: true });
      }

      // Webhook: NOWPayments IPN callback with constant-time HMAC-SHA512 check + idempotency
      if (request.method === "POST" && path === "/v1/ipn") {
        const rawBody = await request.json().catch(() => null);
        if (!rawBody || typeof rawBody !== "object") {
          return jsonResponse({ error: "Invalid JSON body" }, 400);
        }
        const sig = request.headers.get("x-nowpayments-sig") || "";
        const valid = await verifyIpnSignature(rawBody, sig, env.NOWPAYMENTS_IPN_SECRET);
        if (!valid) {
          return jsonResponse({ error: "Invalid IPN signature" }, 401);
        }

        const orderId = String(rawBody.order_id || "");
        const ordMatch = orderId.match(/^ord_(pro_3m|pro_6m|pro_12m)_[0-9]+_[a-f0-9]+$/);
        if (!ordMatch) {
          return jsonResponse({ error: "Malformed order_id" }, 400);
        }
        const plan = PLANS[ordMatch[1]];
        const currency = String(rawBody.price_currency || "").toLowerCase();
        const paidEur = Number(rawBody.price_amount || 0);
        if (currency !== "eur" || paidEur + 0.01 < plan.priceEur) {
          return jsonResponse({ error: "Currency or amount mismatch" }, 400);
        }

        const result = await fulfillOrderOnVerifiedIpn(env, orderId, plan, rawBody);
        return jsonResponse({ ok: true, ...result });
      }

      return jsonResponse({ error: "Not found" }, 404);
    } catch (_err) {
      return jsonResponse({ error: "Internal server error" }, 500);
    }
  },
};
