# Customer Support Helpdesk

A full-stack ticketing/helpdesk application.

- **Backend:** Java 21, Spring Boot 4, Maven, Spring Data JPA, PostgreSQL, Spring Validation
- **Frontend:** React + Vite (added in Phase 4)

Being built incrementally, phase by phase. See `docs/` for phase notes as they're added.

## Current status: Phase 1 complete

- Backend skeleton with a health endpoint (`GET /api/health`)
- Database configuration wired to environment variables (no secrets in source)

## Prerequisites

- Java 21
- Maven 3.9+
- PostgreSQL running locally, with a `customer_support_db` database
- (Later phases) Node.js + npm for the frontend

## Backend: environment variables

The backend reads DB configuration from environment variables (see `.env.example` for the
full list). Spring Boot does **not** load `.env` files automatically, so set these as real
environment variables in your shell before running the app.

PowerShell (current session only):

```powershell
$env:DB_HOST = "localhost"
$env:DB_PORT = "5432"
$env:DB_NAME = "customer_support_db"
$env:DB_USERNAME = "your_db_user"
$env:DB_PASSWORD = "your_db_password"
```

## Running the backend

```powershell
cd backend
mvn spring-boot:run
```

The API runs at `http://localhost:8080`.

## Testing the backend

```powershell
curl http://localhost:8080/api/health
```

Expected response:

```json
{"status":"UP","service":"customer-support-backend","timestamp":"..."}
```
