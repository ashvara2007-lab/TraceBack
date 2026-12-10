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

Application settings in `src/main/resources/application.properties` cover:

- `app.cors.allowed-origins`: defaults to `http://127.0.0.1:5500,http://localhost:5500`.
- `app.matching.*`: weights (`40` name, `30` description, `20` category, `10` location), `date-window-days` (`7`), and score thresholds.
- `app.points.*`: `found-item-reported` (`5`) and `return-completed-finder` (`25`).
- `app.profile.*`: suggested `departments` and `academic-years`.

## Run & Test

```powershell
# Run the server (http://localhost:8080)
.\mvnw.cmd spring-boot:run

# Run tests
.\mvnw.cmd test
```

See the root [README.md](../README.md) for the full endpoint list and frontend setup.
