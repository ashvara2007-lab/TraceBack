# TraceBack – Campus Lost & Found Management System

TraceBack is a college-campus-focused Lost & Found platform designed to help students and faculty report lost belongings, register found items, identify potential matches, and securely coordinate the return of lost items.

The platform provides a structured process for connecting people who have lost belongings with people who have found them.

## Features

### 1. Authentication & Authorization
- User registration and login.
- Password encryption using BCrypt.
- JWT-based authentication.
- Protected API endpoints.
- User-specific resource access and ownership validation.

### 2. Lost Item Management
- Create Lost Reports.
- Retrieve all Lost Reports.
- Retrieve reports created by the authenticated user.
- Retrieve individual reports.
- Delete reports with ownership verification.
- Optional image upload.

### 3. Found Item Management
- Register found belongings.
- Mandatory image upload for Found Items.
- Retrieve all Found Items.
- Retrieve items created by the authenticated user.
- Retrieve individual items.
- Delete items with ownership verification.

### 4. Image Management
- Image upload and storage using MongoDB GridFS.
- Image retrieval through dedicated API endpoints.
- Integration with Lost Reports and Found Items.

### 5. Matching Engine
- Identifies potential matches between Lost Reports and Found Items.
- Compares item categories, campus locations, and calendar dates.
- Returns candidate matches for a Lost Report.
- Considers the availability status of Found Items.

**Note:** Matching identifies potential candidates and does not independently verify ownership.

### 6. Item Request Management
- Claimants can submit requests for matching Found Items.
- Ownership-identifying details can be submitted with a request.
- Claimants can view their sent requests.
- Finders can view requests received for their items.
- Both request participants can retrieve request details.
- Only the finder can accept or reject a request.
- Duplicate requests for the same Lost Report and Found Item pair are prevented.
- Accepting a request updates the associated item and report statuses.
- Rejecting a request leaves the Found Item available.

### 7. Validation & Exception Handling
- Request validation.
- Invalid input handling.
- Centralized global exception handling.
- Appropriate HTTP error responses.
- Unauthorized access protection.

## Technology Stack

| Component | Technology |
|---|---|
| Backend | Java |
| Framework | Spring Boot |
| Security | Spring Security |
| Authentication | JWT |
| Password Encryption | BCrypt |
| Database | MongoDB Atlas |
| File Storage | MongoDB GridFS |
| API Testing | Postman |
| Build Tool | Maven |

## Application Workflow

1. A user registers and logs in.
2. A user creates a Lost Report.
3. Another user independently registers a Found Item.
4. The Matching Engine identifies possible matches.
5. The claimant submits an Item Request with ownership-identifying details.
6. The finder reviews the request.
7. The finder accepts or rejects the request.
8. Following acceptance, the item can proceed through the contact and return process.

## API Endpoints

### Authentication

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/auth/register` | Register a user |
| POST | `/api/auth/login` | Authenticate a user |

### Lost Reports

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/lost-reports` | Create a Lost Report |
| GET | `/api/lost-reports` | Retrieve all Lost Reports |
| GET | `/api/lost-reports/my` | Retrieve user's Lost Reports |
| GET | `/api/lost-reports/{id}` | Retrieve a specific report |
| DELETE | `/api/lost-reports/{id}` | Delete a Lost Report |
| GET | `/api/lost-reports/{reportId}/matches` | Find matching Found Items |

### Found Items

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/found-items` | Create a Found Item |
| GET | `/api/found-items` | Retrieve all Found Items |
| GET | `/api/found-items/my` | Retrieve user's Found Items |
| GET | `/api/found-items/{id}` | Retrieve a specific item |
| DELETE | `/api/found-items/{id}` | Delete a Found Item |

### Item Requests

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/requests` | Submit an item request |
| GET | `/api/requests/sent` | Retrieve sent requests |
| GET | `/api/requests/received` | Retrieve received requests |
| GET | `/api/requests/{id}` | Retrieve request details |
| PUT | `/api/requests/{id}/accept` | Accept an item request |
| PUT | `/api/requests/{id}/reject` | Reject an item request |

**Authentication:** All endpoints other than registration and login require a valid JWT.

## Item Status Management

| Record | Initial Status | After Acceptance | After Rejection |
|---|---|---|---|
| Lost Report | OPEN | MATCHED | OPEN |
| Found Item | AVAILABLE | CLAIMED | AVAILABLE |
| Item Request | PENDING | ACCEPTED | REJECTED |

## Project Testing

Backend functionality has been tested using Postman.

Completed testing includes:

- User registration and login.
- JWT authentication and authorization.
- Lost Report CRUD operations.
- Found Item CRUD operations.
- Image upload and retrieval.
- Matching Engine functionality.
- Item Request creation and retrieval.
- Finder acceptance and rejection.
- Ownership and access-control checks.
- Input validation and exception handling.

**Item Request Management:** 34 Postman test cases completed.

**Previous backend testing:** 31 Postman test cases completed.

## Upcoming Development

The following features are planned for future implementation:

- Stronger ownership verification workflow.
- Secure handling of ownership evidence.
- Contact privacy and controlled phone-number access.
- Protected access to original item images.
- Item return confirmation.
- Lost and Found case closure.
- Notifications for request updates.
- Frontend development and integration.
- End-to-end testing and deployment.

## Project Objective

TraceBack aims to simplify the campus Lost & Found process by providing a centralized platform for reporting, matching, claiming, verifying, and returning misplaced belongings.

The long-term goal is to make recovering lost belongings easier, more organized, and more secure within college campuses.
