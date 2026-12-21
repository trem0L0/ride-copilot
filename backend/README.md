# Tafer Backend (Cloudflare Workers + D1 + KV)

API HTTPS serverless pour Tafer (`app.tafer`) :
- `GET /v1/config` — sert `parser_config.json` depuis KV (en retirant automatiquement les clés sensibles)
- `POST /v1/license/activate` & `POST /v1/license/status` — validation des licences côté serveur (D1)
- `POST /v1/promo/redeem` — gestion des codes promo avec limite d'usage (D1)
- `POST /v1/traffic/route` — proxy TomTom Routing API avec cache 120s (clé TomTom stockée côté serveur uniquement)
- `POST /v1/telemetry` — remplace `webhook.site` (stockage télémétrie anonymisée & feedback dans D1)
- `POST /v1/admin/config` & `POST /v1/admin/licenses` — administration protégée par `ADMIN_TOKEN`

## Déploiement en 5 minutes

```powershell
cd backend
npm install
npx wrangler login

# 1. Créer la base D1 et le namespace KV (copie les IDs dans wrangler.toml)
npx wrangler d1 create tafer-db
npx wrangler kv namespace create CONFIG_KV

# 2. Initialiser le schéma SQL en production
npm run db:init:remote

# 3. Configurer les secrets côté Cloudflare
npx wrangler secret put ADMIN_TOKEN
npx wrangler secret put TOMTOM_API_KEY

# 4. Déployer
npm run deploy
```

## Pousser `parser_config.json` sur le backend

```powershell
Invoke-RestMethod -Method Post `
  -Uri "https://tafer-api.<ton-subdomain>.workers.dev/v1/admin/config" `
  -Headers @{ Authorization = "Bearer <TON_ADMIN_TOKEN>" } `
  -ContentType "application/json" `
  -InFile "..\parser_config.json"
```

## Créer une clé de licence

```powershell
Invoke-RestMethod -Method Post `
  -Uri "https://tafer-api.<ton-subdomain>.workers.dev/v1/admin/licenses" `
  -Headers @{ Authorization = "Bearer <TON_ADMIN_TOKEN>" } `
  -ContentType "application/json" `
  -Body '{"license_key":"TAFER-PRO-001","plan":"monthly","duration_days":30,"max_activations":1}'
```
