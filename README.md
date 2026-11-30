# TraceBack

TraceBack is a Lost and Found platform built using Java, Spring Boot and MongoDB. It allows users to report lost and found items, manage their reports and upload item images. The platform aims to help users recover their belongings through intelligent item matching.

## Features

- User registration and login using JWT authentication.
- Password encryption using BCrypt.
- Create, retrieve and delete lost item reports.
- Create, retrieve and delete found item records.
- Image upload and retrieval using MongoDB GridFS.
- Unique tracking IDs for lost reports (`LOST-xxxx`) and found items (`FOUND-xxxx`).
- Authentication and user ownership-based authorization.
- Input validation and centralized exception handling.

## Tech Stack

- Java
- Spring Boot
- Spring Security
- JWT
- BCrypt
- MongoDB Atlas
- MongoDB GridFS
- Postman

## Project Structure

```text
com.traceback.traceback
├── controller
├── dto
├── exception
├── model
├── repository
├── security
├── service
└── TracebackApplication.java
```

## Setup and Installation

### Clone the Repository

```bash
git clone <repository-url>
cd TraceBack
```

### Configure Environment Variables

Configure the following environment variables:

- `MONGODB_URI` – MongoDB connection URI.
- `JWT_SECRET` – Secret key used for JWT signing.

### Application Configuration

Ensure `application.properties` uses the environment variables:

```properties
spring.mongodb.uri=${MONGODB_URI}
spring.mongodb.database=TraceBack

jwt.secret=${JWT_SECRET}
jwt.expiration=86400000

spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=10MB
```

### Run the Application

Run the `TracebackApplication.java` main class.

The application runs locally at:

```text
http://localhost:8080
```

## API Testing

The APIs are tested using Postman, covering:

- User registration and login.
- Lost report operations.
- Found item operations.
- Image upload and retrieval.
- Authentication and authorization.
- Validation and error handling.

## Database

TraceBack uses MongoDB Atlas for database storage and GridFS for image storage.

- `users` – Stores user information.
- `lostReports` – Stores lost item reports.
- `foundItems` – Stores found item records.
- `counters` – Generates sequential tracking IDs.
- `fs.files` and `fs.chunks` – GridFS collections used for image storage.

## Future Enhancements

- Lost and found item similarity matching.
- Advanced search and filtering.
- Claim and ownership verification.
- Match notifications.
- Image-based similarity detection.

## Project Status

The core backend functionality has been implemented, including authentication, Lost and Found APIs, image storage, validation and authorization. The smart matching engine and additional recovery workflows are planned for future development.
