# Inbound Email → Automatic Ticket Creation — Architecture (Phase 7)

> **Provider note:** this document was written against the Microsoft Graph implementation and
> its architecture/flow/security sections below apply equally to any provider, since none of it
> lives above the `InboundEmailService` interface. **Gmail is the default active provider**
> today (`MAIL_PROVIDER=GMAIL`, or unset) via `GmailInboundEmailService` — see
> [gmail-email-setup.md](gmail-email-setup.md) for its setup and environment variables. Graph
> remains available via `MAIL_PROVIDER=MICROSOFT_GRAPH`; everywhere below that says "Graph" or
> "Microsoft Graph" describes that alternate provider specifically.

Reuses the same Microsoft Graph App Registration and environment variables as
[microsoft-graph-email-setup.md](microsoft-graph-email-setup.md) (`AZURE_TENANT_ID`,
`AZURE_CLIENT_ID`, `AZURE_CLIENT_SECRET`, `SUPPORT_EMAIL`) — nothing new to configure beyond
granting the App Registration `Mail.Read` in addition to `Mail.Send`, and one optional new
variable for poll frequency.

## Why polling, not a webhook, at this stage

Microsoft Graph offers two ways to observe new mail: poll `GET /mailFolders/Inbox/messages` on
a timer, or register a change-notification subscription that Graph pushes to a public HTTPS
webhook. A webhook needs a publicly reachable, Microsoft-validated endpoint and a renewal job
(mail subscriptions expire after ~4230 minutes) — meaning a tunnel (ngrok) or a real Azure
deployment just to test locally. Polling needs neither, and behaves identically on `localhost`
and in Azure.

This is implemented as polling (`InboundEmailPoller`, `@Scheduled`, default 60s) behind an
`InboundEmailService` interface specifically so the retrieval mechanism can be swapped for a
webhook receiver later **without touching ticket business logic at all** — a webhook handler
would just call the same `EmailToTicketService.processMessage(InboundEmailMessage)` that the
poller calls today.

## Permissions

- `Mail.Read` (Application permission) — required to poll the mailbox. Separate grant from
  `Mail.Send`, same tenant-wide admin-consent requirement.
- Both are **application permissions**, not delegated: a headless backend has no signed-in user
  to hold a delegated refresh token for.
- `Mail.Read` is if anything more sensitive than `Mail.Send` (it can read every mailbox in the
  org without an Application Access Policy scoping it down) — see the setup guide's
  recommendation to apply one.
- A personal Microsoft/Outlook.com account has no Exchange Online mailbox and cannot support
  either of these application-permission Graph mail APIs at all.

## Architecture

```
Microsoft Graph (support mailbox)
        │  poll every N seconds (InboundEmailPoller)
        ▼
MicrosoftGraphInboundEmailService   (only class that knows about Graph)
   - lists unread messages, converts HTML bodies to plain text before returning them
   - screens attachments by size/content-type via Graph's lightweight metadata endpoint
     BEFORE downloading full content
        │  List<InboundEmailMessage>  (plain record, no HTML, provider-agnostic)
        ▼
EmailToTicketService                (all ticket-matching/dedup/customer logic; provider-agnostic)
   - processMessage(): dedup check → find-or-create customer → create ticket OR add comment
   - processNewEmails(): the fetch/attach/mark-processed loop, with per-message failure isolation
        │
        ▼
TicketService / TicketAttachmentService / existing Phase 1-6 code, unmodified in shape
```

`EmailToTicketService` never imports anything from `com.helpdesk.support.inboundemail` except
the interface and the message/attachment records — it has no idea Graph exists.

## Ticket source

`Ticket.source` (`WEB` | `EMAIL`), `Ticket.graphConversationId` (nullable). Existing tickets were
backfilled to `WEB` via a manual migration (`ALTER TABLE tickets ADD COLUMN source ... DEFAULT
'WEB'`) since the column is `NOT NULL` and the table already had real rows — the same class of
migration as Phase 6's `email_logs` change, but additive here since data existed.

## Processing flow

1. `InboundEmailPoller.poll()` fires on schedule → `EmailToTicketService.processNewEmails()`.
2. Fetches unread messages (capped at 25/poll) from the configured mailbox.
3. For each message, `processMessage()` runs as **one atomic transaction**:
   a. Reject if malformed (no sender, no Graph message id) — logged and marked processed so a
      permanently-broken message isn't retried forever.
   b. Duplicate check (see below) — skip silently if already handled.
   c. Decide new-ticket vs. existing-ticket (see thread matching below).
   d. Find-or-create the customer by email.
   e. Create the ticket (`TicketService.createTicketFromEmail`, reuses the same "ticket created"
      confirmation email as a web-created ticket) **or** append a public comment to the existing
      ticket (reuses `TicketService.addComment` directly — the exact same method public replies
      already use, so an inbound reply is indistinguishable from any other public comment to the
      rest of the app).
   f. Record a `processed_inbound_emails` row.
4. Attachments are handled **after** step 3 commits, by the plain (non-transactional) poll loop —
   see "Attachment failure isolation" below for why that's a hard requirement, not a style choice.
5. The message is marked read in Graph (best-effort; see duplicate prevention).

## Duplicate prevention

Source of truth: the `processed_inbound_emails` table, keyed by Graph's `internetMessageId`
(the RFC 5322 `Message-ID` header — stable across systems) with `providerMessageId` (Graph's own
mailbox-scoped id) as a secondary unique key and fallback. Before any DB write, `processMessage`
checks both; if either matches, the message is skipped entirely.

Marking the message read in Graph afterward is a **secondary, best-effort optimization** to
reduce how often an already-handled message gets re-fetched — not the correctness mechanism.
If that PATCH call fails (network blip, Graph outage), the message stays unread and gets
re-fetched next poll, but the database check makes reprocessing a no-op regardless. This was a
deliberate design choice specifically so Graph-side flakiness in `markProcessed` can never
cause a duplicate ticket, only a wasted (harmless) re-check.

## Baseline / polling checkpoint (Gmail) — never ticket historical mail

Unlike Graph's `isRead eq false` filter, Gmail polling does **not** rely on read/unread state at
all, because a personal Gmail inbox already has mail in it - some of it unread - before this
service ever starts watching it. Relying on unread state alone would turn every one of those
pre-existing messages (and any old unread mail a person just hasn't gotten to) into a ticket the
first time polling ran.

Instead, `GmailInboundEmailService` persists a checkpoint (`mail_poll_state` table, one row per
provider+mailbox, via `MailPollStateService`):

1. **First poll ever** for a mailbox (no row exists yet): no messages are returned. The service
   looks up whatever is currently the newest message in the inbox and persists its timestamp as
   the baseline - or "now" if the inbox is empty. Everything at or before that instant is
   historical and will never become a ticket.
2. **Every later poll**: only fetches (`in:inbox after:<checkpoint>`) and returns messages with a
   `receivedAt` strictly after the checkpoint, regardless of read/unread state. This is enforced
   twice - once by the Gmail query (coarse, whole-second precision, keeps the fetch small) and
   again by an in-process `isAfter` check (exact, millisecond precision) - so Gmail's query
   granularity can never let a boundary message slip through.
3. **After each poll's batch is attempted**, `EmailToTicketService` advances the checkpoint to the
   newest message that is fully handled (ticketed, or permanently discarded as malformed) -
   counted contiguously from the start of the (oldest-first) batch. A message left pending retry
   (a transient failure) caps how far the checkpoint can move, so it is never skipped on the next
   poll - see `EmailToTicketService`'s javadoc for why.
4. The checkpoint is a normal DB row, so a restart resumes from wherever it left off - it is never
   re-initialized, and old mail is never reprocessed, as long as the row still exists.

The existing `processed_inbound_emails` dedup check (above) is unaffected and still runs on every
message - the checkpoint's job is purely to stop the mailbox's entire history from being fetched
and considered on every poll; duplicate prevention within that reduced window is still that
table's job. Microsoft Graph does not have this problem in the same way today (it already had a
narrower `isRead eq false` filter), so this checkpoint is Gmail-specific for now.

**Resetting the checkpoint for testing** (e.g. to re-verify baseline behavior against a fresh
mailbox state): `DELETE FROM mail_poll_state WHERE provider = 'GMAIL';` and restart the backend
(or wait for the next poll) - the very next poll re-establishes a fresh baseline from whatever is
then the newest message in the inbox, and nothing older than that will become a ticket.

## Thread matching (reply → existing ticket, not a new one)

1. **Primary: `conversationId`.** Recorded on the ticket the moment it's created from an email.
   Exchange computes `conversationId` from the thread's normalized subject and headers - it
   groups a real reply thread even if the visible subject changes, and can't be forged by a
   third party crafting an email (it's server-assigned, not something in the message a sender
   controls).
2. **Fallback: `[TKT-000123]` in the subject.** Every customer-facing notification (ticket
   created, public reply, resolved, closed) now uses the subject format
   `[TKT-000123] <original ticket subject>` specifically so this fallback has something to find
   regardless of what a mail client does on reply (typically prepending "Re:"). **This fallback
   is only trusted if the sender's email matches that ticket's actual customer** — otherwise
   anyone who learns or guesses a ticket number could get their message spliced into a stranger's
   ticket thread. A reference to an unknown ticket, or one belonging to a different customer, is
   logged as a warning and the message is filed as a **new** ticket instead — it never gets
   silently dropped or misdirected.

## Customer creation/matching

Find-or-create by email, case-insensitive, matching the existing `users.email` unique
constraint. New customers get `role=CUSTOMER`, name from the email's display name (falling back
to the title-cased local-part of the address, e.g. `jane.doe@x.com` → "Jane.doe"). A
unique-constraint race (two polls resolving the same brand-new sender at once) is handled by
catching the violation and re-reading the row that won, rather than failing the message.

## Attachment handling and failure isolation

Attachments are screened by size and content type against the same allow-list used for manual
uploads (`AttachmentProperties`) using Graph's attachment-metadata endpoint *before* downloading
full content, so an oversized or disallowed attachment's bytes are never pulled over the wire.

Each attachment is then persisted via `TicketAttachmentService.attachFromBytes` (a byte-array
sibling of the existing multipart `uploadAttachment`, extracted so both share one validation
path and one Blob Storage integration) — from the **plain, non-`@Transactional`**
`processNewEmails` loop, not from inside `processMessage`'s transaction. This is not a style
choice: `TicketAttachmentService` is itself `@Transactional`, and if it were called from inside
processMessage's own transaction, Spring's AOP advice marks the *shared* transaction
rollback-only the instant it throws — catching that exception one frame up does not undo the
marking, and processMessage's own commit would then fail with `UnexpectedRollbackException`,
losing the ticket and comment over nothing more than an unconfigured Blob Storage account.
Calling it from a caller with no ambient transaction means every attachment gets its own fresh,
independent transaction, so one bad or unreachable attachment can never take the ticket down
with it. (This is the same class of transaction-propagation pitfall already found and fixed
twice in the Phase 6 notification path.)

If Blob Storage isn't configured (true in this local environment), every attachment is skipped
with a warning log — the ticket and its message are created normally regardless.

## Security

- **HTML never rendered or stored.** `MicrosoftGraphInboundEmailService` converts an HTML body
  to plain text (via jsoup's tree parser, not regex, specifically because regex tag-stripping is
  unreliable against malformed/obfuscated markup) *before* the message ever leaves that class.
  Tickets and comments store and the frontend renders plain text only.
- **Oversized messages/attachments**: attachments are size-checked before download (above);
  message bodies are truncated at 50,000 characters.
- **Unsupported attachment types**: rejected against the same allow-list as manual uploads.
- **Duplicate processing**: see above.
- **Spoofed ticket numbers**: see thread matching above - the sender-identity check is the
  specific defense.
- **Internal notes**: the inbound path only ever calls `addComment(..., isInternal=false)` - it
  has no code path that can create or expose an internal note, and never touches existing ones.

## New environment variable

| Variable | Default | Purpose |
|---|---|---|
| `MAIL_POLL_INTERVAL_MS` | `60000` | How often (ms) to poll the mailbox. Optional. Provider-agnostic (was `INBOUND_EMAIL_POLL_INTERVAL_MS` prior to the Gmail provider being added). |

No other new variables for the Graph provider — inbound mail reuses `AZURE_TENANT_ID`/
`AZURE_CLIENT_ID`/`AZURE_CLIENT_SECRET`/`SUPPORT_EMAIL` exactly as configured for outbound mail.
The Gmail provider has its own set — see [gmail-email-setup.md](gmail-email-setup.md).

## New APIs

- `GET /api/tickets?source=EMAIL|WEB` (in addition to the existing status/priority/agent filters)
- `POST /api/inbound-email/poll` — manually triggers one poll cycle immediately (returns
  `{"processed": N}`) instead of waiting for the schedule; convenient once real Graph credentials
  are configured and you want to see a just-sent test email turn into a ticket right away.

## Testing performed

- **Mocked, no Graph/mailbox involved**: `EmailToTicketServiceTest` (Mockito) covers every
  scenario in the phase checklist - new/known customer, duplicate message, reply threading,
  unknown/spoofed ticket references, malformed email, attachment failure isolation, provider
  outage - plus the checkpoint-advancement contract added for the Gmail baseline feature: all
  messages succeed, a transient failure mid-batch caps advancement before it, a transient failure
  on the very first message advances nothing, a malformed (permanently-discarded) message still
  counts as handled, and an empty batch advances nothing.
- **Mocked HTTP, realistic Graph/Gmail JSON shapes**: `MicrosoftGraphInboundEmailServiceTest`
  (`MockRestServiceServer`) proves the request construction and response parsing against
  Graph's documented message/attachment JSON shapes, including the oversized-attachment
  short-circuit. `GmailInboundEmailServiceTest` (same technique) does the equivalent for the
  Gmail provider, additionally covering the two Gmail-specific loop-protection cases (self-sent
  message, `Auto-Submitted` header) and the baseline/checkpoint behavior: first poll ever
  establishes a baseline and returns nothing (both a populated and an empty inbox), an old
  message at or before the checkpoint is filtered out even if Gmail's query returns it, the
  `after:<epoch>` query parameter is built from the persisted checkpoint, and a batch is always
  returned oldest-first.
- **`MailPollStateServiceTest`** (Mockito, no DB): the checkpoint read/initialize/advance logic in
  isolation - initializing is a no-op if a row already exists, advancing never moves the
  checkpoint backward, advancing a not-yet-initialized mailbox is a no-op.
- **Real database, no Graph**: `EmailToTicketServiceIntegrationTest` (2 cases, `@SpringBootTest`)
  calls `processMessage` directly against this project's actual PostgreSQL database (no mocks),
  proving the transaction/propagation design holds against a real connection pool - not just
  that it reads correctly. Wrapped in a test-managed transaction that rolls back afterward, so
  repeated runs never accumulate rows.
- **Not performed, and not claimed**: a live call to a real Microsoft Graph endpoint with a real
  Exchange Online mailbox. That requires credentials this environment doesn't have.

## Testing against a real Microsoft 365 mailbox, later

1. Grant the App Registration `Mail.Read` (Application), admin-consented, in addition to the
   existing `Mail.Send` - see [microsoft-graph-email-setup.md](microsoft-graph-email-setup.md).
2. Set the same four environment variables already used for outbound mail.
3. Send a real email to the configured `SUPPORT_EMAIL` address.
4. Either wait up to `INBOUND_EMAIL_POLL_INTERVAL_MS`, or call `POST /api/inbound-email/poll`.
5. Confirm a new ticket appears with `source=EMAIL` and the correct sender as its customer.
6. Reply to the confirmation email you receive; poll again; confirm the reply lands as a comment
   on the *same* ticket, not a new one.
