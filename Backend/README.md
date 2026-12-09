# TraceBack Backend

Spring Boot REST API for the TraceBack campus lost and found system.

## Configuration

Copy `.env.example` to `.env` inside `Backend/` and fill in your MongoDB Atlas URI and JWT secret:

```properties
MONGODB_URI=mongodb+srv://<username>:<password>@<cluster>.mongodb.net/
MONGODB_DATABASE=TraceBack
JWT_SECRET=<your-secret-key>
JWT_EXPIRATION=86400000
```

CORS allows `http://127.0.0.1:5500` and `http://localhost:5500` by default. You can override this with `app.cors.allowed-origins` in `src/main/resources/application.properties`.

## Run & Test

```powershell
# Run the server (http://localhost:8080)
.\mvnw.cmd spring-boot:run

# Run tests
.\mvnw.cmd test
```

See the root [README.md](../README.md) for the full endpoint list and frontend setup.
