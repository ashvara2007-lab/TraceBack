# TraceBack

A campus lost and found web application built with Spring Boot, MongoDB Atlas, and vanilla HTML/CSS/JavaScript.

Users can report lost items, register found items with photos, match lost reports against found items, submit ownership claims, verify ownership before accepting a claim, and confirm physical handover and receipt.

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

- **Auth & JWT:** Register and log in with BCrypt-hashed passwords and stateless JWT bearer authentication.
- **Lost Reports & Found Items:** Create, list, view, and delete reports/items with category, campus location, date, and GridFS image storage (optional photo for lost reports, optional/supported photo upload for found items — required in the frontend form).
- **Matching:** Find candidate found items for a given lost report based on category, location, date, and availability.
- **Claims & Ownership Verification:** Submit a claim linking a lost report to a found item with ownership details. Finders can verify ownership, accept, or reject requests.
- **Handover & Contact Sharing:** After acceptance, finder and claimant confirm handover and receipt. Phone numbers stay private on user profiles and are only exposed to the other participant once a claim is accepted.
- **Notifications:** Unread count, unread list, and mark-as-read endpoints for claim updates.
- **Protected Images:** Uploaded images are stored in GridFS and served only to authorized users via `/api/images/{imageId}`.

## API Endpoints

All endpoints except `/api/auth/**` require `Authorization: Bearer <token>`.

| Group | Endpoints |
|---|---|
| Auth | `POST /api/auth/register`, `POST /api/auth/login` |
| Lost Reports | `POST /api/lost-reports`, `GET /api/lost-reports`, `GET /api/lost-reports/my`, `GET /api/lost-reports/{id}`, `DELETE /api/lost-reports/{id}`, `GET /api/lost-reports/{reportId}/matches` |
| Found Items | `POST /api/found-items`, `GET /api/found-items`, `GET /api/found-items/my`, `GET /api/found-items/{id}`, `DELETE /api/found-items/{id}` |
| Requests | `POST /api/requests`, `GET /api/requests/sent`, `GET /api/requests/received`, `GET /api/requests/{id}`, `PUT /api/requests/{id}/verify-ownership`, `PUT /api/requests/{id}/accept`, `PUT /api/requests/{id}/reject`, `PUT /api/requests/{id}/confirm-handover`, `PUT /api/requests/{id}/confirm-receipt` |
| Users & Contact | `GET /api/users/me`, `PUT /api/users/me/phone`, `GET /api/users/requests/{requestId}/contact` |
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

The API runs on `http://localhost:8080`. CORS is configured in `SecurityConfig` for `http://127.0.0.1:5500` and `http://localhost:5500` (override with `app.cors.allowed-origins` in `application.properties` if needed).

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
