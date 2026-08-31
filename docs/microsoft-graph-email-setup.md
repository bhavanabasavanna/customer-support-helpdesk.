# Microsoft Graph Email — Configuration Guide

The backend sends and reads ticket-related email via Microsoft Graph using the OAuth2
client-credentials flow (application permission, not delegated). All environment-specific
values are read from environment variables at runtime — there is no code path that differs
between a personal/test tenant and a company tenant. Moving between them means changing
environment variables only.

Sending (Phase 6) and reading (Phase 7 — see [inbound-email.md](inbound-email.md) for the full
inbound architecture) both authenticate against the same App Registration and mailbox, so both
require permissions granted on it: `Mail.Send` for outgoing notifications, `Mail.Read` for
polling the mailbox for new support requests and replies.

## Required environment variables

| Variable | What it is | Where to find it |
|---|---|---|
| `AZURE_TENANT_ID` | Directory (tenant) ID of the Entra ID tenant hosting the App Registration | Entra ID → App registrations → your app → Overview |
| `AZURE_CLIENT_ID` | Application (client) ID of the App Registration | Same Overview page |
| `AZURE_CLIENT_SECRET` | A client secret value generated for the App Registration | Entra ID → App registrations → your app → Certificates & secrets (shown once at creation) |
| `SUPPORT_EMAIL` | The mailbox the app sends *as* | Whichever mailbox you granted `Mail.Send` access to |

None of these have defaults. If any are unset, the app still starts and every other feature
(tickets, comments, attachments) works normally — only notification emails are affected, and
each attempt is recorded in `email_log` with `status=FAILED` and a clear reason, never a crash
and never a failed ticket operation.

## What does NOT change between environments

- No Java code changes.
- No React code changes.
- No rebuild — only environment variables at deploy/run time.
- `https://graph.microsoft.com` (the API endpoint) and `https://graph.microsoft.com/.default`
  (the OAuth scope) are Microsoft's global commercial-cloud values, identical for every
  organization. The tenant you actually authenticate against is determined entirely by the
  access token obtained using `AZURE_TENANT_ID` — not by anything in the URL.

## Moving from a personal/test tenant to the company tenant

1. In the company's Entra ID, create (or reuse) an App Registration:
   - API permissions → Microsoft Graph → **Application permissions** → `Mail.Send` and
     `Mail.Read`.
   - **Grant admin consent** (requires a Global Admin or Privileged Role Admin in that tenant —
     a personal Microsoft account has no tenant admin and cannot do this at all).
   - Certificates & secrets → generate a client secret.
   - Strongly recommended: have an Exchange admin apply an **Application Access Policy**
     scoping this app to only the company support mailbox, so it can't send as (or read) any
     other mailbox in the tenant. This matters even more for `Mail.Read`, which can otherwise
     read every mailbox in the organization.
2. Update exactly these four environment variables, wherever the backend actually runs
   (local shell, `.env`-style config, App Service application settings, container/Kubernetes
   secret, etc.):
   - `AZURE_TENANT_ID` → company tenant ID
   - `AZURE_CLIENT_ID` → company app registration's client ID
   - `AZURE_CLIENT_SECRET` → company app's client secret (never commit this)
   - `SUPPORT_EMAIL` → the company's real support mailbox address
3. Restart the backend. That's the entire migration.

## Verifying it's working

- `GET /api/tickets/{id}/email-logs` shows each attempt's status (`PENDING` / `SENT` /
  `FAILED`), recipient, subject, and — on failure — a specific error message.
- The frontend's ticket detail page shows the same information under "Notifications."
- Nothing here ever requires touching source code, only the four variables above.

For verifying inbound mail (a customer's email turning into a ticket, and replies threading
onto it), see [inbound-email.md](inbound-email.md).
