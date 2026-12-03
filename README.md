# TraceBack – Campus Lost & Found System

TraceBack is a college-campus Lost & Found platform that helps students report lost belongings, register found items and identify potential matches.

## Tech Stack
- Java, Spring Boot
- Spring Security, JWT, BCrypt
- MongoDB Atlas, Spring Data MongoDB
- MongoDB GridFS
- Maven, Postman

## Implemented Features
- User registration and login with JWT authentication.
- Lost Report and Found Item management.
- Image upload and retrieval using GridFS.
- Automatic sequential IDs.
- Matching based on category, campus location and date.
- Ownership checks, validation and centralized exception handling.

## API Endpoints

| Method | Endpoint |
|---|---|
| POST | `/api/auth/register` |
| POST | `/api/auth/login` |
| POST | `/api/lost-reports` |
| GET | `/api/lost-reports` |
| GET | `/api/lost-reports/my` |
| GET | `/api/lost-reports/{id}` |
| DELETE | `/api/lost-reports/{id}` |
| GET | `/api/lost-reports/{reportId}/matches` |
| POST | `/api/found-items` |
| GET | `/api/found-items` |
| GET | `/api/found-items/my` |
| GET | `/api/found-items/{id}` |
| DELETE | `/api/found-items/{id}` |
| GET | `/api/images/{imageId}` |

## Setup

1. Clone the repository.
2. Configure MongoDB and JWT credentials in a root `.env` file.
3. Run:

```bash
mvnw.cmd spring-boot:run
```

Backend URL: `http://localhost:8080`

## Testing
All 31 Postman API test cases passed, covering authentication, CRUD operations, images, matching, validation and security.

## Upcoming Work
- Item request management.
- Ownership verification.
- Accept/reject workflow.
- Contact privacy and item return.
- Frontend integration.

**TraceBack – Making Lost Things Easier to Find.**
