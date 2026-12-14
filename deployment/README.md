# TraceBack Deployment Guide (Vercel Frontend + Render Backend + MongoDB Atlas)

This guide covers deploying TraceBack cleanly using **Vercel** for the static Progressive Web App (PWA) frontend, **Render** (Docker) for the Spring Boot backend, and **MongoDB Atlas** for database + GridFS image storage.

---

## Architecture & Vercel Compatibility Summary

| Layer | Directory | Target Platform | Why |
| :--- | :--- | :--- | :--- |
| **Frontend (Static + PWA)** | `Frontend/` | **Vercel** | Serves HTML/CSS/Vanilla JS/PWA assets over HTTPS at the Edge CDN (required for PWA installability and rear-camera QR scanning). |
| **Backend (Java 27 + Spring Boot 4.2)** | `Backend/` | **Render (Docker)** | Traditional static Vercel deployments cannot host Java servers. While Vercel Container Runtime (Fluid Compute) supports Docker containers, it scales to zero as stateless functions (multi-second JVM cold starts and Atlas connection churn). Keeping Spring Boot on Render gives an always-warm JVM process, stable MongoDB/GridFS connection pooling, and `$PORT` binding via `Backend/Dockerfile`. |
| **Database & GridFS** | MongoDB Atlas | **MongoDB Atlas** | Stores users, lost reports, found items, matches, requests, notifications, points, and GridFS images (`TraceBack` database). |

> **Note:** Existing Render (`Backend/Dockerfile`, `https://traceback-17fd.onrender.com`) and Cloudflare Workers deployments remain unaffected.

---

## What Is Already Prepared vs. Manual Steps

### Prepared in Repository
- `Frontend/js/config.js` points `API_BASE_URL` to `https://traceback-17fd.onrender.com`.
- `Frontend/vercel.json` configures PWA cache-control headers (`max-age=0, must-revalidate` on `/service-worker.js`, `/manifest.json`, `/index.html`, `css/*`, `js/*`), `Service-Worker-Allowed: /`, security headers, and `Permissions-Policy: camera=(self)`.
- `Frontend/service-worker.js` caches only static frontend shell assets and never caches `/api/` responses, cross-origin responses, non-GET requests, or `Authorization` headers.
- `Backend/Dockerfile` builds with Java 27 (`eclipse-temurin:27-jdk`), runs `./mvnw clean package -DskipTests`, exposes `8080`, and binds `--server.port=${PORT:-8080}`.
- `Backend/.dockerignore` prevents `.env`, `target/`, and IDE files from being copied into Docker image layers.
- `Backend/src/main/java/com/traceback/traceback/controller/HealthController.java` exposes public `GET /api/health` for deployment probes.
- `Backend/src/main/java/com/traceback/traceback/security/SecurityConfig.java` supports scoped CORS origin patterns via `CORS_ALLOWED_ORIGINS` (or `APP_CORS_ALLOWED_ORIGINS`) without unrestricted `*` wildcards.
- `Backend/.env.example` documents all required placeholders without real secrets.

### Requires Manual Dashboard Configuration
1. **Vercel Frontend Project Setup** (import GitHub repo + set Root Directory `Frontend`).
2. **Render Backend Environment Variables & Health Check Path** (set `CORS_ALLOWED_ORIGINS` to include your live Vercel domain, verify Atlas & JWT secrets).
3. **MongoDB Atlas Network Access** (allow Render outbound IPs or `0.0.0.0/0` if dynamic IPs are used, with strong DB user credentials).

---

## 1. Importing & Deploying Frontend on Vercel

1. Sign in to [Vercel](https://vercel.com) and click **Add New... -> Project**.
2. Import the GitHub repository: `https://github.com/ashvara2007-lab/TraceBack`.
3. Configure Project Settings:
   - **Project Name:** `traceback` (or preferred name)
   - **Framework Preset:** `Other`
   - **Root Directory:** `Frontend`
   - **Build Command:** *(leave empty / override off — static HTML/CSS/JS requires no build step)*
   - **Output Directory:** `.` *(or default)*
   - **Install Command:** *(leave empty)*
4. Click **Deploy**.
5. After deployment finishes, copy the assigned production URL (for example, `https://traceback-app.vercel.app`).

---

## 2. Backend Deployment Configuration (Render)

If creating or reviewing the Render Web Service:
- **Repository:** `https://github.com/ashvara2007-lab/TraceBack`
- **Root Directory:** `Backend`
- **Runtime / Environment:** `Docker` (uses `Backend/Dockerfile`)
- **Health Check Path:** `/api/health`
- **Production URL:** `https://traceback-17fd.onrender.com`

---

## 3. Environment Variables (Backend)

Configure these in **Render -> Service -> Environment** (never commit real secrets or `.env` files):

| Variable | Purpose | Required | Default Value |
| :--- | :--- | :--- | :--- |
| `MONGODB_URI` | MongoDB Atlas SRV connection string (`mongodb+srv://...`) | **Mandatory** | None |
| `MONGODB_DATABASE` | Target MongoDB database name | Optional | `TraceBack` |
| `JWT_SECRET` | HMAC-SHA signing key for JWTs (minimum 32 UTF-8 chars / 256 bits) | **Mandatory** | None |
| `JWT_EXPIRATION` | JWT token validity duration in milliseconds | Optional | `86400000` (24 hours) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated frontend origins allowed by Spring Security CORS (exact URLs or scoped patterns like `https://*.vercel.app`) | **Mandatory in production** | `http://127.0.0.1:5500,http://localhost:5500` |
| `APP_CORS_ALLOWED_ORIGINS` | Alternate Spring property-style env var supported for backward compatibility | Optional | Falls back to `CORS_ALLOWED_ORIGINS` |
| `GOOGLE_CLIENT_ID` | Google OAuth Web Client ID for verifying Google Sign-In ID tokens | Optional (enables Google Sign-In) | Empty (disabled) |
| `GOOGLE_CLIENT_SECRET` | Google OAuth Client Secret (backend-only; reserved if server auth-code exchange is enabled) | Optional | Empty |
| `PORT` | HTTP server port injected automatically by Render / container platform | Optional (auto-set by host) | `8080` |

> **Important CORS Example for Vercel + Local Dev:**
> ```text
> CORS_ALLOWED_ORIGINS=https://your-vercel-project.vercel.app,https://*.vercel.app,http://127.0.0.1:5500,http://localhost:5500
> ```
> Avoid using a bare `*` wildcard; `SecurityConfig` explicitly filters `*` out to prevent unrestricted cross-origin access.

---

## 4. MongoDB Atlas Configuration

1. In MongoDB Atlas -> **Database Access**, ensure the database user has `readWrite` permissions on the `TraceBack` database (covers standard collections and GridFS `fs.files` / `fs.chunks`).
2. In MongoDB Atlas -> **Network Access**, allow Render egress IP ranges (or add `0.0.0.0/0` only if dynamic Render IPs require it, paired with a strong password and TLS).
3. Verify `MONGODB_URI` uses `mongodb+srv://...` and matches the credentials configured in Render.

---

## 4b. Google Sign-In OAuth Setup (Optional)

1. Open [Google Cloud Console](https://console.cloud.google.com/) -> **APIs & Services -> Credentials**.
2. Configure the **OAuth consent screen** (`External` or internal campus Workspace, App name: `TraceBack`, user support email).
3. Create **OAuth client ID -> Web application**:
   - **Authorized JavaScript origins:**
     - `https://<your-vercel-app>.vercel.app`
     - `http://127.0.0.1:5500` (if testing locally)
4. Copy the generated **Client ID** into Render Environment Variables:
   - `GOOGLE_CLIENT_ID=<your-client-id>.apps.googleusercontent.com`
   - Keep any `GOOGLE_CLIENT_SECRET` strictly in backend environment variables if used later; never commit it to Git or put it in `Frontend/`.
5. Redeploy Render. The frontend automatically detects `googleEnabled: true` via `GET /api/auth/config` and shows **Continue with Google**, while `POST /api/auth/google` cryptographically verifies Google ID tokens against Google's public JWKS keys on the backend before issuing a TraceBack JWT.

---

## 5. Production API URL & CORS Verification

1. Verify `Frontend/js/config.js` contains:
   ```js
   export const API_BASE_URL = "https://traceback-17fd.onrender.com";
   ```
2. Verify backend health check responds `200 OK`:
   ```text
   GET https://traceback-17fd.onrender.com/api/health
   -> {"status":"UP","service":"TraceBack"}
   ```
3. Confirm in Browser DevTools **Network** tab on your Vercel URL that:
   - API calls go to `https://traceback-17fd.onrender.com/api/...` (zero calls to `localhost`).
   - Preflight `OPTIONS` requests return `200 OK` with `Access-Control-Allow-Origin` matching your Vercel URL.

---

## 6. Post-Deployment End-to-End Verification

### Registration & Login
1. Open the deployed Vercel URL on HTTPS.
2. Register two distinct accounts (e.g., User A and User B) with valid email, 10-digit mobile number, and password.
3. Log out and sign back in using email + password and mobile + password.
4. Confirm protected calls (`/api/users/me`, `/api/dashboard/summary`, `/api/images/{id}`) carry `Authorization: Bearer <token>`.

### Two-Device QR Handover Verification
1. **Device 1 (Claimant - User A):** Report a lost item (e.g., `OnePlus Buds Pro 2`, `Electronics`, `Library`).
2. **Device 2 (Finder - User B):** Report a matching found item with an uploaded image (`+5` points awarded).
3. **Device 1:** Open **Matches**, verify the match details and Found Item image load securely, and submit a claim request.
4. **Device 2:** Open **My Requests**, verify ownership, accept the request, and click **Show Handover QR** (`POST /api/requests/{id}/qr-token`).
5. **Device 1 (Mobile HTTPS):** Open **My Requests**, tap **Scan Handover QR**, grant camera permission, scan the QR code on Device 2 (or test manual code entry), and verify the request marks `Completed`, the Finder earns `+25` points (`30` total), the Claimant remains at `0` return points, and the returned item is archived from active listings.

### Installing the PWA on a Phone
- **Android (Chrome/Edge):** Open the Vercel HTTPS URL -> wait for prompt or tap browser menu (`⋮`) -> **Install app** / **Add to Home screen** -> verify TraceBack launches standalone without browser URL bar.
- **iOS (Safari):** Open the Vercel HTTPS URL in Safari -> tap **Share** (`□↑`) -> **Add to Home Screen** -> verify icon (`apple-touch-icon.png`) and standalone launch.

---

## 7. Troubleshooting Common Deployment Errors

| Symptom | Likely Cause | Fix |
| :--- | :--- | :--- |
| `Failed to fetch` / CORS blocked in browser | `CORS_ALLOWED_ORIGINS` on Render does not include your `https://*.vercel.app` or custom domain URL. | Add the exact Vercel URL (and/or `https://*.vercel.app`) to `CORS_ALLOWED_ORIGINS` in Render and redeploy/restart. |
| First login takes 30-50 seconds | Render free tier spun down on idle (cold start). | Wait ~30s for JVM boot or upgrade Render tier / hit `/api/health` to wake container. |
| `401 Unauthorized` on protected endpoints or images | Expired/missing JWT or mismatched `JWT_SECRET` across restarts. | Set a fixed `JWT_SECRET` env var in Render and sign in again. |
| Camera won't start for QR scanning | Site opened over non-HTTPS origin or camera permission denied. | Always open the `https://` Vercel URL, allow camera access in browser site settings, or use the manual QR code field. |
| Users see old frontend code after deploy | Cached service worker or CDN edge copy. | Verify `Frontend/vercel.json` is deployed (`max-age=0, must-revalidate` on `service-worker.js` and HTML) and hard-refresh / reopen installed PWA. |
| Found item image broken after redeploy | Different Atlas database selected or missing `MONGODB_URI`. | Ensure `MONGODB_URI` and `MONGODB_DATABASE` (`TraceBack`) stay consistent across deployments. |
