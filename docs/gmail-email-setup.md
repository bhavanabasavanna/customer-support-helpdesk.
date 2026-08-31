# Gmail Email — Configuration Guide

The backend sends and reads ticket-related email via the Gmail API using OAuth 2.0 with a
long-lived refresh token (there is no app-only/service-account option for a personal Gmail
mailbox — that requires Google Workspace with domain-wide delegation). This is the **default**
mail provider (`MAIL_PROVIDER=GMAIL`, or unset). Microsoft Graph remains available as an
alternate provider (`MAIL_PROVIDER=MICROSOFT_GRAPH`) — see
[microsoft-graph-email-setup.md](microsoft-graph-email-setup.md) — but nothing in this app
requires it.

Sending and reading both authenticate as the same Gmail account, using two scopes:
`gmail.modify` (read mail + mark it read) and `gmail.send` (send mail). No broader scope is
requested — see [Scopes](#scopes-requested) below.

## Required environment variables

| Variable | What it is | Where to find it |
|---|---|---|
| `GOOGLE_CLIENT_ID` | OAuth 2.0 Client ID | Google Cloud Console → APIs & Services → Credentials |
| `GOOGLE_CLIENT_SECRET` | OAuth 2.0 Client secret | Same Credentials page |
| `GOOGLE_REFRESH_TOKEN` | Long-lived token obtained once, out-of-band (see below) | You generate this yourself — see [Obtaining the refresh token](#obtaining-the-refresh-token) |
| `SUPPORT_MAILBOX` | The Gmail address the app sends as / reads from | The Gmail account you set this up for, e.g. `supportcompany@gmail.com` |

None of these have defaults. If any are unset, the app still starts and every other feature
(tickets, comments, attachments, assignment, notifications) works normally — only email
sending/reading is affected: outbound attempts are recorded in `email_log` with
`status=FAILED`, and inbound polling simply finds nothing, until configured. Never a crash and
never a failed ticket operation.

## One-time Google Cloud Console setup

1. Create (or reuse) a Google Cloud project at [console.cloud.google.com](https://console.cloud.google.com).
2. **Enable the Gmail API**: APIs & Services → Library → search "Gmail API" → Enable.
3. **Configure the OAuth consent screen**: APIs & Services → OAuth consent screen.
   - User type: **External** (a personal Gmail account can't use Internal, which is
     Workspace-only).
   - Add the support Gmail account's own address under **Test users** — you must authenticate as
     this account in the next step, and while the app is in "Testing" publishing status only
     test users can complete the consent flow at all.
   - **Known limitation:** Google's refresh-token lifetime rules for apps that are not fully
     verified/published can differ from a fully verified production app. If you find
     `GOOGLE_REFRESH_TOKEN` stops working after a period of time, check the app's current
     publishing status and verification requirements in Cloud Console — moving the OAuth
     consent screen to "In production" is the usual fix. This is a Google policy detail that
     can change over time; there is nothing in this codebase that depends on which state you're
     in, only Google's own token-issuance behavior.
4. **Create credentials**: APIs & Services → Credentials → Create Credentials → OAuth client ID
   → Application type **Desktop app**. This gives you the `GOOGLE_CLIENT_ID` and
   `GOOGLE_CLIENT_SECRET` values above.

## Obtaining the refresh token

This is a one-time, manual step performed by a developer/admin — the resulting token then lives
only in the backend's environment configuration, never in source control or the frontend.

Using [Google's OAuth 2.0 Playground](https://developers.google.com/oauthplayground):

1. Click the gear icon (top right) → check **"Use your own OAuth credentials"** → paste in your
   `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`.
2. In the left panel, enter these two scopes manually and click **Authorize APIs**:
   ```
   https://www.googleapis.com/auth/gmail.modify
   https://www.googleapis.com/auth/gmail.send
   ```
3. Sign in with the **support Gmail account** (the one added as a test user above) and grant
   consent.
4. Click **Exchange authorization code for tokens**. Copy the **Refresh token** value shown —
   that is `GOOGLE_REFRESH_TOKEN`. The access token shown alongside it is short-lived and not
   needed; the backend exchanges the refresh token for its own access tokens at runtime.

Set the four variables (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REFRESH_TOKEN`,
`SUPPORT_MAILBOX`) as environment variables wherever the backend runs. Never commit
`GOOGLE_CLIENT_SECRET` or `GOOGLE_REFRESH_TOKEN` to source control.

## Scopes requested

| Scope | Why |
|---|---|
| `https://www.googleapis.com/auth/gmail.modify` | Read inbound messages/attachments and remove the `UNREAD` label after processing. Does **not** allow permanent deletion of anything. |
| `https://www.googleapis.com/auth/gmail.send` | Send outbound notification/reply email. Cannot read the mailbox. |

No broader scope (`https://mail.google.com/`, or `gmail.readonly` on its own) is requested.

## Verifying it's working

- `GET /api/tickets/{id}/email-logs` shows each outbound attempt's status (`PENDING` / `SENT` /
  `FAILED`), recipient, subject, and — on failure — a specific error message.
- The frontend's ticket detail page shows the same information under "Notifications."
- Send a real email to `SUPPORT_MAILBOX` from any other account — within `MAIL_POLL_INTERVAL_MS`
  (default 60s) a new ticket should appear with status `OPEN` and source `EMAIL`.

## Switching providers

Set `MAIL_PROVIDER=MICROSOFT_GRAPH` and the four `AZURE_*`/`SUPPORT_EMAIL` variables (see
[microsoft-graph-email-setup.md](microsoft-graph-email-setup.md)) instead — no code change
required either way. Exactly one provider is active at a time.
