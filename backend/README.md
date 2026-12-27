# PartFinder Backend Proxy

Lightweight Node.js/Express proxy that handles **DigiKey Product Information v4** OAuth2 (`client_credentials` with automatic token caching & refresh) and **Mouser Search API v1** key authentication, normalizes both JSON payloads into the unified Android `Component` schema, and merges offers by MPN.

## Setup

1. Copy `.env.example` to `.env` and add your credentials:
   ```bash
   cp .env.example .env
   ```
2. Install dependencies and run the proxy:
   ```bash
   npm install
   npm run dev
   ```
3. Verify health:
   ```bash
   curl http://localhost:8080/health
   ```
4. To switch the Android app from mock data to this proxy, set `USE_MOCK_REPOSITORY` to `false` in `app/build.gradle.kts` (the default `PROXY_BASE_URL` `http://10.0.2.2:8080/` already targets your host machine from the Android Emulator).

## Endpoints

- `GET /health` — Reports server status and whether DigiKey/Mouser env vars are configured.
- `POST /api/search` (and `GET /api/search?q=10k+0603`) — Fans out concurrently to DigiKey v4 + Mouser, normalizes footprints & specs, merges offers by MPN, and applies filters.
- `GET /api/part/:mpn` — Exact MPN lookup merged across both distributors.
- `POST /api/replacements` — Searches in-stock parts matching the reference category and normalized footprint.
