export interface Env {
  DB: D1Database;
  CONFIG_KV: KVNamespace;
  ADMIN_TOKEN: string;
  TOMTOM_API_KEY?: string;
  APP_API_KEY?: string;
  TRAFFIC_LIMITER?: RateLimit;
  TELEMETRY_LIMITER?: RateLimit;
  AUTH_LIMITER?: RateLimit;
}

const DAY_MS = 24 * 60 * 60 * 1000;
const MAX_BODY_BYTES = 64 * 1024; // 64 KB cap per request
const CONFIG_KV_KEY = "parser_config_json";

function jsonResponse(data: unknown, status = 200, extraHeaders: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "x-content-type-options": "nosniff",
      "cache-control": "no-store",
      ...extraHeaders,
    },
  });
}

function constantTimeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

function isAuthorizedAdmin(request: Request, env: Env): boolean {
  const token = env.ADMIN_TOKEN?.trim();
  if (!token) return false;
  const auth = request.headers.get("authorization") ?? "";
  if (!auth.startsWith("Bearer ")) return false;
  return constantTimeEqual(auth.slice(7).trim(), token);
}

function isAuthorizedApp(request: Request, env: Env): boolean {
  const expected = env.APP_API_KEY?.trim();
  if (!expected) return true; // Optional shared header until app sends X-Tafer-Key
  const provided = (request.headers.get("x-tafer-key") ?? "").trim();
  return constantTimeEqual(provided, expected);
}

async function checkRateLimit(
  limiter: RateLimit | undefined,
  request: Request,
  bucket: string
): Promise<Response | null> {
  if (!limiter) return null;
  const ip = request.headers.get("cf-connecting-ip") ?? "unknown";
  const { success } = await limiter.limit({ key: `${bucket}:${ip}` });
  if (!success) {
    return jsonResponse(
      { ok: false, error: "Rate limit exceeded" },
      429,
      { "retry-after": "60" }
    );
  }
  return null;
}

async function readJsonBody<T = Record<string, unknown>>(request: Request): Promise<T | null> {
  const contentLength = Number(request.headers.get("content-length") ?? "0");
  if (contentLength > MAX_BODY_BYTES) return null;
  const text = await request.text();
  if (text.length > MAX_BODY_BYTES) return null;
  try {
    return JSON.parse(text) as T;
  } catch {
    return null;
  }
}

/**
 * Strips server-only fields from parser_config before returning to mobile clients.
 */
export function sanitizeConfigForClient(raw: Record<string, unknown>): Record<string, unknown> {
  const copy: Record<string, unknown> = structuredClone(raw);
  delete copy.tomtom_api_key;
  if (copy.billing && typeof copy.billing === "object") {
    const billing = copy.billing as Record<string, unknown>;
    delete billing.valid_license_keys;
    delete billing.blocked_phones;
  }
  return copy;
}

async function handleGetConfig(env: Env): Promise<Response> {
  const stored = await env.CONFIG_KV.get(CONFIG_KV_KEY);
  if (!stored) {
    return jsonResponse({ error: "Config not initialized. Push via POST /v1/admin/config." }, 404);
  }
  try {
    const parsed = JSON.parse(stored) as Record<string, unknown>;
    const sanitized = sanitizeConfigForClient(parsed);
    return jsonResponse(sanitized, 200, {
      "cache-control": "public, max-age=60, stale-while-revalidate=300",
    });
  } catch {
    return jsonResponse({ error: "Corrupted config in KV" }, 500);
  }
}

async function handleLicenseStatus(request: Request, env: Env): Promise<Response> {
  const body = await readJsonBody<{ install_id?: string }>(request);
  const installId = body?.install_id?.trim() ?? "";
  if (installId.length < 6 || installId.length > 128) {
    return jsonResponse({ ok: false, error: "Invalid install_id" }, 400);
  }

  const row = await env.DB.prepare(
    "SELECT state, expires_at_ms, blocked, block_reason FROM device_entitlements WHERE install_id = ?"
  )
    .bind(installId)
    .first<{ state: string; expires_at_ms: number; blocked: number; block_reason: string }>();

  const now = Date.now();
  if (!row) {
    return jsonResponse({ ok: true, state: "TRIAL", expires_at_ms: 0, days_remaining: 0, blocked: false, server_now_ms: now });
  }
  if (row.blocked) {
    return jsonResponse({
      ok: true,
      state: "EXPIRED",
      expires_at_ms: 0,
      days_remaining: 0,
      blocked: true,
      message: row.block_reason || "Access paused",
      server_now_ms: now,
    });
  }
  if (row.expires_at_ms > now) {
    const daysRemaining = Math.max(1, Math.ceil((row.expires_at_ms - now) / DAY_MS));
    return jsonResponse({
      ok: true,
      state: "PRO",
      expires_at_ms: row.expires_at_ms,
      days_remaining: daysRemaining,
      blocked: false,
      server_now_ms: now,
    });
  }
  return jsonResponse({ ok: true, state: "EXPIRED", expires_at_ms: row.expires_at_ms, days_remaining: 0, blocked: false, server_now_ms: now });
}

async function handleLicenseActivate(request: Request, env: Env): Promise<Response> {
  const body = await readJsonBody<{ install_id?: string; license_key?: string }>(request);
  const installId = body?.install_id?.trim() ?? "";
  const licenseKey = (body?.license_key ?? "").trim().toUpperCase();

  if (installId.length < 6 || licenseKey.length < 6) {
    return jsonResponse({ ok: false, message: "Invalid install_id or license_key" }, 400);
  }

  const lic = await env.DB.prepare(
    "SELECT license_key, plan, duration_days, max_activations, active FROM licenses WHERE license_key = ?"
  )
    .bind(licenseKey)
    .first<{ license_key: string; plan: string; duration_days: number; max_activations: number; active: number }>();

  if (!lic || !lic.active) {
    return jsonResponse({ ok: false, message: "License key not recognized or inactive" }, 403);
  }

  const currentDevice = await env.DB.prepare(
    "SELECT expires_at_ms, blocked FROM device_entitlements WHERE install_id = ?"
  )
    .bind(installId)
    .first<{ expires_at_ms: number; blocked: number }>();

  if (currentDevice?.blocked) {
    return jsonResponse({ ok: false, message: "Device access is paused" }, 403);
  }

  const now = Date.now();
  const baseStart = Math.max(now, currentDevice?.expires_at_ms ?? 0);
  const expiresAtMs = baseStart + lic.duration_days * DAY_MS;

  // Atomic activation guard: only write if this device or fewer than max_activations hold the key
  const writeRes = await env.DB.prepare(
    `INSERT INTO device_entitlements (install_id, license_key, state, expires_at_ms, blocked, updated_at)
     SELECT ?, ?, 'PRO', ?, 0, datetime('now')
     WHERE (SELECT COUNT(*) FROM device_entitlements WHERE license_key = ? AND install_id != ?) < ?
     ON CONFLICT(install_id) DO UPDATE SET
       license_key = excluded.license_key,
       state = 'PRO',
       expires_at_ms = excluded.expires_at_ms,
       updated_at = datetime('now')`
  )
    .bind(installId, licenseKey, expiresAtMs, licenseKey, installId, lic.max_activations)
    .run();

  if ((writeRes.meta?.changes ?? 0) === 0) {
    return jsonResponse({ ok: false, message: "License key activation limit reached" }, 403);
  }

  return jsonResponse({
    ok: true,
    state: "PRO",
    plan: lic.plan,
    duration_days: lic.duration_days,
    expires_at_ms: expiresAtMs,
    server_now_ms: now,
    message: `License activated! Pro unlocked for ${lic.duration_days} days.`,
  });
}

async function handlePromoRedeem(request: Request, env: Env): Promise<Response> {
  const body = await readJsonBody<{ install_id?: string; code?: string }>(request);
  const installId = body?.install_id?.trim() ?? "";
  const code = (body?.code ?? "").trim().toUpperCase();

  if (installId.length < 6 || code.length < 2) {
    return jsonResponse({ ok: false, message: "Invalid promo code" }, 400);
  }

  const promo = await env.DB.prepare(
    "SELECT code, type, days, percent, label, max_uses, used_count, active FROM promo_codes WHERE code = ?"
  )
    .bind(code)
    .first<{
      code: string;
      type: string;
      days: number;
      percent: number;
      label: string;
      max_uses: number;
      used_count: number;
      active: number;
    }>();

  if (!promo || !promo.active || promo.used_count >= promo.max_uses) {
    return jsonResponse({ ok: false, message: `Invalid or expired promo code: ${code}` }, 404);
  }

  // Atomic per-device claim + usage-cap increment to prevent concurrent double-redemption
  const claim = await env.DB.prepare(
    "INSERT OR IGNORE INTO promo_redemptions (install_id, code) VALUES (?, ?)"
  )
    .bind(installId, code)
    .run();

  if ((claim.meta?.changes ?? 0) === 0) {
    return jsonResponse({ ok: false, message: "Promo code already redeemed on this device" }, 409);
  }

  const inc = await env.DB.prepare(
    "UPDATE promo_codes SET used_count = used_count + 1 WHERE code = ? AND active = 1 AND used_count < max_uses"
  )
    .bind(code)
    .run();

  if ((inc.meta?.changes ?? 0) === 0) {
    await env.DB.prepare("DELETE FROM promo_redemptions WHERE install_id = ? AND code = ?")
      .bind(installId, code)
      .run();
    return jsonResponse({ ok: false, message: `Invalid or expired promo code: ${code}` }, 404);
  }

  if (promo.type === "free_days" && promo.days > 0) {
    const currentDevice = await env.DB.prepare(
      "SELECT expires_at_ms FROM device_entitlements WHERE install_id = ?"
    )
      .bind(installId)
      .first<{ expires_at_ms: number }>();

    const expiresAtMs = Math.max(Date.now(), currentDevice?.expires_at_ms ?? 0) + promo.days * DAY_MS;
    await env.DB.prepare(
      `INSERT INTO device_entitlements (install_id, state, expires_at_ms, blocked, updated_at)
       VALUES (?, 'PRO', ?, 0, datetime('now'))
       ON CONFLICT(install_id) DO UPDATE SET
         state = 'PRO',
         expires_at_ms = excluded.expires_at_ms,
         updated_at = datetime('now')`
    )
      .bind(installId, expiresAtMs)
      .run();

    return jsonResponse({
      ok: true,
      unlocked_pro: true,
      discount_percent: 100,
      expires_at_ms: expiresAtMs,
      server_now_ms: Date.now(),
      message: promo.label || `Unlocked ${promo.days} days free Pro`,
    });
  }

  return jsonResponse({
    ok: true,
    unlocked_pro: false,
    discount_percent: Math.min(100, Math.max(1, promo.percent)),
    message: promo.label || `${promo.percent}% off applied`,
  });
}

async function handleTrafficRoute(request: Request, env: Env): Promise<Response> {
  const apiKey = env.TOMTOM_API_KEY?.trim();
  if (!apiKey) {
    return jsonResponse({ error: "Traffic service not configured" }, 503);
  }

  const body = await readJsonBody<{
    from_lat?: number;
    from_lng?: number;
    to_lat?: number;
    to_lng?: number;
    travel_mode?: string;
  }>(request);

  if (
    !body ||
    typeof body.from_lat !== "number" ||
    typeof body.from_lng !== "number" ||
    typeof body.to_lat !== "number" ||
    typeof body.to_lng !== "number"
  ) {
    return jsonResponse({ error: "Invalid coordinates" }, 400);
  }

  const mode = body.travel_mode === "motorcycle" ? "motorcycle" : "car";
  const url =
    `https://api.tomtom.com/routing/1/calculateRoute/` +
    `${body.from_lat.toFixed(5)},${body.from_lng.toFixed(5)}:${body.to_lat.toFixed(5)},${body.to_lng.toFixed(5)}/json` +
    `?key=${encodeURIComponent(apiKey)}&traffic=true&routeRepresentation=summaryOnly&departAt=now&travelMode=${mode}`;

  const upstream = await fetch(url, {
    cf: { cacheTtl: 120, cacheEverything: true },
  });

  if (!upstream.ok) {
    return jsonResponse({ error: `Upstream HTTP ${upstream.status}` }, 502);
  }

  const data = (await upstream.json()) as {
    routes?: Array<{
      summary?: {
        travelTimeInSeconds?: number;
        trafficDelayInSeconds?: number;
        lengthInMeters?: number;
      };
    }>;
  };
  const summary = data.routes?.[0]?.summary;
  if (!summary || typeof summary.travelTimeInSeconds !== "number") {
    return jsonResponse({ error: "No route summary returned" }, 502);
  }

  return jsonResponse({
    travel_time_min: Math.max(1, Math.round(summary.travelTimeInSeconds / 60)),
    traffic_delay_min: Math.max(0, Math.round((summary.trafficDelayInSeconds ?? 0) / 60)),
    distance_km: (summary.lengthInMeters ?? 0) / 1000,
    travel_mode: mode,
  });
}

async function handleTelemetry(request: Request, env: Env): Promise<Response> {
  const body = await readJsonBody<Record<string, unknown>>(request);
  if (!body) {
    return jsonResponse({ ok: false, error: "Invalid or oversized JSON payload" }, 400);
  }

  const installId = String(body.install_id ?? "unknown").slice(0, 64);
  const source = String(body.source ?? "unknown").slice(0, 64);
  const eventType = String(body.event_type ?? "unknown").slice(0, 64);
  const appVersion = String(body.app_version ?? "").slice(0, 32);

  if (eventType === "FeedbackMessage" && typeof body.feedback_message === "string") {
    await env.DB.prepare(
      "INSERT INTO feedback_messages (install_id, category, message, app_version) VALUES (?, ?, ?, ?)"
    )
      .bind(
        installId,
        String(body.feedback_category ?? "general").slice(0, 32),
        body.feedback_message.slice(0, 2000),
        appVersion
      )
      .run();
  }

  await env.DB.prepare(
    "INSERT INTO telemetry_events (install_id, source, event_type, app_version, payload_json) VALUES (?, ?, ?, ?, ?)"
  )
    .bind(installId, source, eventType, appVersion, JSON.stringify(body).slice(0, 16384))
    .run();

  return jsonResponse({ ok: true });
}

async function handleAdminPushConfig(request: Request, env: Env): Promise<Response> {
  if (!isAuthorizedAdmin(request, env)) {
    return jsonResponse({ error: "Unauthorized" }, 401);
  }
  const text = await request.text();
  try {
    JSON.parse(text);
  } catch {
    return jsonResponse({ error: "Invalid JSON" }, 400);
  }
  await env.CONFIG_KV.put(CONFIG_KV_KEY, text);
  return jsonResponse({ ok: true, bytes: text.length });
}

async function handleAdminCreateLicense(request: Request, env: Env): Promise<Response> {
  if (!isAuthorizedAdmin(request, env)) {
    return jsonResponse({ error: "Unauthorized" }, 401);
  }
  const body = await readJsonBody<{
    license_key?: string;
    plan?: string;
    duration_days?: number;
    max_activations?: number;
    notes?: string;
  }>(request);

  const key = (body?.license_key ?? "").trim().toUpperCase();
  if (key.length < 6) {
    return jsonResponse({ error: "license_key must be at least 6 chars" }, 400);
  }
  await env.DB.prepare(
    `INSERT INTO licenses (license_key, plan, duration_days, max_activations, active, notes)
     VALUES (?, ?, ?, ?, 1, ?)
     ON CONFLICT(license_key) DO UPDATE SET
       plan = excluded.plan,
       duration_days = excluded.duration_days,
       max_activations = excluded.max_activations,
       active = 1,
       notes = excluded.notes`
  )
    .bind(
      key,
      body?.plan ?? "pro",
      body?.duration_days ?? 30,
      body?.max_activations ?? 1,
      body?.notes ?? ""
    )
    .run();

  return jsonResponse({ ok: true, license_key: key });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    const { pathname } = url;
    const method = request.method;

    if (method === "GET" && pathname === "/health") {
      return jsonResponse({ ok: true, service: "tafer-api" });
    }

    if (pathname.startsWith("/v1/admin/")) {
      if (method === "POST" && pathname === "/v1/admin/config") {
        return handleAdminPushConfig(request, env);
      }
      if (method === "POST" && pathname === "/v1/admin/licenses") {
        return handleAdminCreateLicense(request, env);
      }
      return jsonResponse({ error: "Not found" }, 404);
    }

    if (!isAuthorizedApp(request, env)) {
      return jsonResponse({ error: "Forbidden" }, 403);
    }

    if (method === "GET" && pathname === "/v1/config") {
      return handleGetConfig(env);
    }
    if (method === "POST" && pathname === "/v1/license/status") {
      const limited = await checkRateLimit(env.AUTH_LIMITER, request, "license-status");
      if (limited) return limited;
      return handleLicenseStatus(request, env);
    }
    if (method === "POST" && pathname === "/v1/license/activate") {
      const limited = await checkRateLimit(env.AUTH_LIMITER, request, "license-activate");
      if (limited) return limited;
      return handleLicenseActivate(request, env);
    }
    if (method === "POST" && pathname === "/v1/promo/redeem") {
      const limited = await checkRateLimit(env.AUTH_LIMITER, request, "promo-redeem");
      if (limited) return limited;
      return handlePromoRedeem(request, env);
    }
    if (method === "POST" && pathname === "/v1/traffic/route") {
      const limited = await checkRateLimit(env.TRAFFIC_LIMITER, request, "traffic");
      if (limited) return limited;
      return handleTrafficRoute(request, env);
    }
    if (method === "POST" && pathname === "/v1/telemetry") {
      const limited = await checkRateLimit(env.TELEMETRY_LIMITER, request, "telemetry");
      if (limited) return limited;
      return handleTelemetry(request, env);
    }

    return jsonResponse({ error: "Not found" }, 404);
  },

  async scheduled(_controller: ScheduledController, env: Env): Promise<void> {
    await env.DB.prepare(
      "DELETE FROM telemetry_events WHERE created_at < datetime('now', '-7 days')"
    ).run();
  },
};
