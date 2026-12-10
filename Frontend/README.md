# TraceBack Frontend

Static frontend for TraceBack built with HTML, CSS, and vanilla JavaScript (ES modules).

## Files

- `index.html` - Auth views, compact overview dashboard, lost/found item pages, matches, requests, profile, settings, and dialogs.
- `css/style.css` - Layout, component styles, and light/dark theme variables.
- `js/config.js` - `API_BASE_URL` setting (defaults to `http://localhost:8080`).
- `js/api.js` - Fetch wrapper, Bearer token header handling, and validation error parsing.
- `js/auth.js` - Login (email or mobile number), registration, and `localStorage` session helpers.
- `js/app.js` - Navigation, topbar bell/account menus, matching, claims/verification, points history, profile/avatar upload, and settings.

## Running Locally

1. Start the Spring Boot backend on `http://localhost:8080`.
2. Open `Frontend/index.html` with VS Code **Live Server** (`http://127.0.0.1:5500` or `http://localhost:5500`).
3. If your backend or Live Server uses a different port, update `Frontend/js/config.js` and `app.cors.allowed-origins` in `Backend/src/main/resources/application.properties`.
