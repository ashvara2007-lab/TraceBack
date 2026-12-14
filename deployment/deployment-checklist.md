# TraceBack Deployment Checklist

Use this checklist before and right after deploying to **Vercel (Frontend)** and **Render (Backend)**.

## Repository & Config Checks (Pre-Deploy)
- [x] `Frontend/js/config.js` points `API_BASE_URL` to `https://traceback-17fd.onrender.com`
- [x] `Frontend/vercel.json` sets `max-age=0, must-revalidate` on `/service-worker.js`, `/manifest.json`, HTML, CSS, and JS
- [x] `Frontend/service-worker.js` excludes `/api/`, cross-origin, non-GET, and `Authorization` requests
- [x] `Frontend/manifest.json` and all icons in `Frontend/icons/` exist and resolve cleanly
- [x] `Frontend/vendor/qrcode.min.js` and `Frontend/vendor/html5-qrcode.min.js` are bundled locally
- [x] `Backend/Dockerfile` uses Java 27 (`eclipse-temurin:27-jdk`) and `--server.port=${PORT:-8080}`
- [x] `Backend/.dockerignore` excludes `.env`, `target/`, and IDE metadata
- [x] `Backend/.env` and credentials are excluded via `.gitignore`
- [x] `Backend/.env.example` contains placeholders only
- [x] `GET /api/health` endpoint added and permitted without auth for platform health checks
- [x] `SecurityConfig` supports configurable `CORS_ALLOWED_ORIGINS` origin patterns

## Manual Dashboard Steps (Vercel, Render, Atlas)
- [ ] **Vercel:** Import `ashvara2007-lab/TraceBack` with Root Directory `Frontend`, Framework Preset `Other`, empty Build Command
- [ ] **Render:** Verify Docker Root Directory is `Backend`, Health Check Path is `/api/health`, and service is live at `https://traceback-17fd.onrender.com`
- [ ] **Render Env Vars:** Set `MONGODB_URI`, `MONGODB_DATABASE`, `JWT_SECRET`, `JWT_EXPIRATION`, and `CORS_ALLOWED_ORIGINS` (containing your `https://*.vercel.app` URL)
- [ ] **MongoDB Atlas:** Verify database user permissions (`readWrite`) and Network Access allow-list

## Post-Deploy Verification
- [ ] `GET https://traceback-17fd.onrender.com/api/health` returns `{"status":"UP","service":"TraceBack"}`
- [ ] Register & log in from the Vercel HTTPS URL (verify zero CORS errors and JWT `Authorization` header works)
- [ ] Upload a Found Item image and view it as the matching Lost Item owner
- [ ] Generate handover QR on finder device and scan with rear camera on claimant phone
- [ ] Verify PWA installability ("Add to Home Screen" / "Install App") and `offline.html` fallback
