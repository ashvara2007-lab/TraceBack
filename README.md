# TraceBack

A campus lost and found web application built with Spring Boot, MongoDB Atlas, and vanilla HTML/CSS/JavaScript.

Users can report lost items, register found items with photos, review automatic matches, verify ownership before accepting claims, confirm physical handover and receipt, and track contribution points.

## Project Structure

```text
TraceBack/
├── Backend/    # Spring Boot 4 / Java 27 REST API
└── Frontend/   # Static HTML, CSS, and ES module JavaScript client
```

## Tech Stack

- **Backend:** Java 27, Spring Boot 4.2, Spring Security, JJWT, Bean Validation
- **Database & File Storage:** MongoDB Atlas, MongoDB GridFS
- **Frontend:** HTML, CSS, Vanilla JavaScript (ES Modules)
- **Build & Test:** Maven Wrapper (`mvnw` / `mvnw.cmd`), JUnit 5, MockMvc

## Implemented Features

- **Auth & JWT:** Register with name, email, and mobile number, and sign in using either email or mobile number with BCrypt-hashed passwords and stateless JWT bearer authentication.
- **Dashboard & Navigation:** Compact overview with active counts, quick actions, and recent activity. Primary sections live in the sidebar (Overview, Lost Items, Found Items, Matches, My Requests); Notifications, Profile, Settings, and Sign Out live in the top-right bar.
- **Lost & Found Listings:** Create, browse, search, and filter active lost reports and found items by category. Returned items and closed reports are archived and removed from active listings and matches after completion.
- **Weighted Matching:** Compares item names, descriptions, categories, campus locations, and a configurable 7-day date window regardless of whether the lost report or found item is created first. Persists matches without duplicate entries or duplicate alerts.
- **Claims, Ownership Verification & Handover:** Claimants submit ownership details for a match or found item; finders review and verify ownership before accepting. Completing both handover and receipt confirmations marks the request `COMPLETED`, the found item `RETURNED`, and the lost report `CLOSED`.
- **Contribution Points:** Finders earn `+5` points for registering a found item and `+25` additional points once the return workflow completes (`COMPLETED`). Lost-item reporters and claimants earn `0` points. Points transactions are recorded in MongoDB with duplicate-award prevention.
- **Profile & Settings:** Profile picture upload in GridFS, editable name, mobile number, department, academic year, and student ID, plus points history. Settings includes password change, Light/Dark/System theme selection, notification preferences, and password-confirmed account deletion.
- **Protected Images & Contact Privacy:** Item images and profile avatars are stored in GridFS and served through `/api/images/{imageId}` only to authorized users (owners, matched claimants for found items, and accepted/completed request participants). Phone numbers stay private until a claim is accepted.

## API Endpoints

All endpoints except `/api/auth/**` require `Authorization: Bearer <token>`.

| Group | Endpoints |
|---|---|
| Auth | `POST /api/auth/register`, `POST /api/auth/login` |
| Dashboard | `GET /api/dashboard/summary` |
| Lost Reports | `POST /api/lost-reports`, `GET /api/lost-reports`, `GET /api/lost-reports/my`, `GET /api/lost-reports/{id}`, `DELETE /api/lost-reports/{id}` |
| Found Items | `POST /api/found-items`, `GET /api/found-items`, `GET /api/found-items/my`, `GET /api/found-items/{id}`, `DELETE /api/found-items/{id}` |
| Matches | `GET /api/matches`, `GET /api/lost-reports/{reportId}/matches` |
| Requests | `POST /api/requests`, `GET /api/requests/sent`, `GET /api/requests/received`, `GET /api/requests/{id}`, `PUT /api/requests/{id}/verify-ownership`, `PUT /api/requests/{id}/accept`, `PUT /api/requests/{id}/reject`, `PUT /api/requests/{id}/confirm-handover`, `PUT /api/requests/{id}/confirm-receipt` |
| Profile & Settings | `GET /api/users/me`, `PUT /api/users/me`, `PUT /api/users/me/phone`, `POST /api/users/me/avatar`, `DELETE /api/users/me/avatar`, `PUT /api/users/me/preferences`, `PUT /api/users/me/password`, `DELETE /api/users/me`, `GET /api/users/requests/{requestId}/contact` |
| Points | `GET /api/points/me` |
| Notifications | `GET /api/notifications`, `GET /api/notifications/unread`, `GET /api/notifications/unread/count`, `PUT /api/notifications/{id}/read`, `PUT /api/notifications/read-all` |
| Images | `GET /api/images/{imageId}` |

## Local Setup

### 1. Backend

Create `Backend/.env` using `Backend/.env.example`:

```properties
MONGODB_URI=mongodb+srv://<username>:<password>@<cluster>.mongodb.net/
MONGODB_DATABASE=TraceBack
JWT_SECRET=<at-least-32-char-secret>
JWT_EXPIRATION=86400000
```

Run from IntelliJ IDEA (`TracebackApplication`) or via Maven Wrapper:

```bash
cd Backend
./mvnw spring-boot:run
```

On Windows PowerShell:

```powershell
cd Backend
.\mvnw.cmd spring-boot:run
```

The API runs on `http://localhost:8080`. CORS is configured in `SecurityConfig` for `http://127.0.0.1:5500` and `http://localhost:5500` (override with `app.cors.allowed-origins` in `application.properties` if needed). Matching weights, date windows, point values, and campus profile options are also configurable in `Backend/src/main/resources/application.properties`.

### 2. Frontend

1. Open the `Frontend` folder (or repo root) in VS Code.
2. Right-click `Frontend/index.html` and select **Open with Live Server** (defaults to `http://127.0.0.1:5500`).
3. If the backend runs on a different host or port, update `API_BASE_URL` in `Frontend/js/config.js`.

## Running Tests

Integration tests run against the `TraceBack_AuditTest` database configured in the test classes (requires valid MongoDB credentials in `Backend/.env`):

```powershell
cd Backend
.\mvnw.cmd test
```
