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

The backend reads all configuration (database, JWT signing, mail provider, attachment storage)
from environment variables — see `.env.example` for the full list with comments. **Spring Boot
does not load `.env` files automatically** — there is no dependency or code in this project that
does that either. Two ways to get these into your shell before running the app:

**Option A — `.env` file + loader script (recommended for local dev):**

```powershell
Copy-Item .env.example .env    # first time only
notepad .env                   # fill in your real values - this file is gitignored, never committed
. .\scripts\load-env.ps1       # loads .env into THIS session's environment variables
```

`scripts/load-env.ps1` only ever prints variable *names* as it loads them, never their values,
so secrets never end up in your terminal history.

**Option B — set variables directly, one session at a time:**

```powershell
$env:DB_USERNAME = "your_db_user"
$env:DB_PASSWORD = "your_db_password"
$env:JWT_SECRET = "your-generated-secret"
# ...and so on for whichever variables you need this session.
```

Either way, the variables only last for the current PowerShell session (or until you close the
window) — there's nothing persistent to "turn off" afterward.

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
