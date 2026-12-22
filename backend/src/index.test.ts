import { describe, it } from "node:test";
import assert from "node:assert/strict";
import worker, { sanitizeConfigForClient, type Env } from "./index.ts";

function makeEnv(overrides: Partial<Env> = {}): Env {
  return {
    DB: {
      prepare: () => ({
        bind: () => ({
          first: async () => null,
          run: async () => ({ meta: { changes: 0 } }),
        }),
        run: async () => ({ meta: { changes: 0 } }),
      }),
    } as unknown as D1Database,
    CONFIG_KV: {
      get: async () =>
        JSON.stringify({
          config_version: "2.4.0",
          tomtom_api_key: "SECRET_KEY",
          billing: {
            beta_enabled: true,
            valid_license_keys: ["SECRET-LIC-1"],
            blocked_phones: ["+919999999999"],
          },
        }),
      put: async () => {},
    } as unknown as KVNamespace,
    ADMIN_TOKEN: "test-admin-secret",
    APP_API_KEY: "test-app-key",
    ...overrides,
  };
}

describe("tafer-api worker", () => {
  it("strips sensitive keys from client config", () => {
    const out = sanitizeConfigForClient({
      config_version: "2.4.0",
      tomtom_api_key: "TOP_SECRET",
      billing: {
        beta_enabled: true,
        valid_license_keys: ["ABC-123"],
        blocked_phones: ["1234567890"],
      },
    });
    assert.equal("tomtom_api_key" in out, false);
    const billing = out.billing as Record<string, unknown>;
    assert.equal("valid_license_keys" in billing, false);
    assert.equal("blocked_phones" in billing, false);
    assert.equal(billing.beta_enabled, true);
  });

  it("blocks /v1/config when APP_API_KEY is set and header is missing", async () => {
    const res = await worker.fetch(new Request("https://api.example/v1/config"), makeEnv());
    assert.equal(res.status, 403);
  });

  it("returns sanitized config when X-Tafer-Key matches", async () => {
    const req = new Request("https://api.example/v1/config", {
      headers: { "x-tafer-key": "test-app-key" },
    });
    const res = await worker.fetch(req, makeEnv());
    assert.equal(res.status, 200);
    const body = (await res.json()) as Record<string, unknown>;
    assert.equal(body.config_version, "2.4.0");
    assert.equal("tomtom_api_key" in body, false);
  });

  it("rejects unauthorized admin config push", async () => {
    const req = new Request("https://api.example/v1/admin/config", {
      method: "POST",
      headers: { authorization: "Bearer wrong" },
      body: "{}",
    });
    const res = await worker.fetch(req, makeEnv());
    assert.equal(res.status, 401);
  });

  it("returns 409 when promo code already redeemed on device", async () => {
    const env = makeEnv({
      DB: {
        prepare: (sql: string) => ({
          bind: () => ({
            first: async () =>
              sql.includes("FROM promo_codes")
                ? { code: "FREE30", type: "free_days", days: 30, percent: 0, label: "", max_uses: 10, used_count: 1, active: 1 }
                : null,
            run: async () => ({ meta: { changes: 0 } }),
          }),
        }),
      } as unknown as D1Database,
    });
    const req = new Request("https://api.example/v1/promo/redeem", {
      method: "POST",
      headers: { "x-tafer-key": "test-app-key", "content-type": "application/json" },
      body: JSON.stringify({ install_id: "device-123456", code: "FREE30" }),
    });
    const res = await worker.fetch(req, env);
    assert.equal(res.status, 409);
  });
});
