import { Lock, Mail } from "lucide-react";
import type { Comment, Ticket, TicketHistoryEntry, UserSummary } from "../../api/types";
import { describeActivity } from "../../lib/ticketActivity";
import { formatDateTime } from "../../lib/format";
import { Avatar } from "../common/Avatar";
import { MessageBody } from "./MessageBody";

type MessageVariant = "customer" | "agent" | "internal";

type TimelineItem =
  | {
      kind: "message";
      id: string;
      at: string;
      variant: MessageVariant;
      authorName: string;
      content: string;
      viaEmail: boolean;
    }
  | {
      kind: "activity";
      id: string;
      at: string;
      text: string;
      icon: ReturnType<typeof describeActivity>["icon"];
      byName?: string;
    };

// History rows for "comment"/"customerReply" describe the exact same event as a Comment already
// carries (see TicketService.addComment / recordInboundEmailMessage, which record one alongside
// the other) - showing both would repeat the same event twice, so only the richer Comment (with
// its actual content) is kept and these two history field names are dropped from the feed.
const HISTORY_FIELDS_SUPERSEDED_BY_COMMENTS = new Set(["comment", "customerReply"]);

function buildTimeline(ticket: Ticket, comments: Comment[], history: TicketHistoryEntry[], users: UserSummary[]): TimelineItem[] {
  const items: TimelineItem[] = [
    {
      kind: "message",
      id: "original",
      at: ticket.createdAt,
      variant: "customer",
      authorName: ticket.customer.name,
      content: ticket.description,
      viaEmail: ticket.source === "EMAIL",
    },
  ];

  for (const comment of comments) {
    items.push({
      kind: "message",
      id: `comment-${comment.id}`,
      at: comment.createdAt,
      variant: comment.isInternal ? "internal" : comment.direction === "INBOUND" ? "customer" : "agent",
      authorName: comment.author.name,
      content: comment.message,
      viaEmail: comment.messageType === "EMAIL",
    });
  }

  const userNameById = new Map(users.map((u) => [u.id, u.name]));
  for (const entry of history) {
    if (HISTORY_FIELDS_SUPERSEDED_BY_COMMENTS.has(entry.fieldChanged)) continue;
    const { text, icon } = describeActivity(entry, userNameById, ticket.source);
    items.push({ kind: "activity", id: `history-${entry.id}`, at: entry.changedAt, text, icon, byName: entry.changedBy?.name });
  }

  return items.sort((a, b) => new Date(a.at).getTime() - new Date(b.at).getTime());
}

const VARIANT_STYLES: Record<MessageVariant, string> = {
  customer: "border-[var(--border-card)] bg-[var(--bg-card)]",
  agent: "border-brand-purple/25 bg-brand-purple/[0.06]",
  internal: "border-brand-amber/40 bg-brand-amber/10",
};

const VARIANT_LABEL: Record<MessageVariant, string> = {
  customer: "Customer",
  agent: "Agent reply",
  internal: "Internal note",
};

function MessageItem({ item }: { item: Extract<TimelineItem, { kind: "message" }> }) {
  return (
    <li className={`min-w-0 rounded-[var(--radius-card)] border p-4 shadow-[var(--shadow-card)] ${VARIANT_STYLES[item.variant]}`}>
      <div className="flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2.5">
          <Avatar name={item.authorName} />
          <div className="min-w-0 leading-tight">
            <p className="truncate text-sm font-medium text-[var(--text-primary)]">{item.authorName}</p>
            <p className="text-xs text-[var(--text-secondary)]">
              {VARIANT_LABEL[item.variant]} · {formatDateTime(item.at)}
            </p>
          </div>
        </div>
        <div className="flex shrink-0 items-center gap-1.5">
          {item.viaEmail && (
            <span className="inline-flex items-center gap-1 rounded-full bg-[var(--bg-section)] px-2.5 py-1 text-xs font-medium text-[var(--text-secondary)] ring-1 ring-inset ring-[var(--border-card)]">
              <Mail className="h-3 w-3" />
              via email
            </span>
          )}
          {item.variant === "internal" && (
            <span className="inline-flex items-center gap-1 rounded-full bg-brand-amber/15 px-2.5 py-1 text-xs font-semibold text-brand-amber ring-1 ring-inset ring-brand-amber/30">
              <Lock className="h-3 w-3" />
              Internal
            </span>
          )}
        </div>
      </div>
      <div className="mt-3">
        <MessageBody text={item.content} />
      </div>
    </li>
  );
}

function ActivityItem({ item }: { item: Extract<TimelineItem, { kind: "activity" }> }) {
  const Icon = item.icon;
  return (
    <li className="flex min-w-0 items-center gap-3 py-1">
      <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-[var(--bg-section)] text-[var(--text-secondary)]">
        <Icon className="h-3.5 w-3.5" strokeWidth={2} />
      </span>
      <p className="min-w-0 truncate text-xs text-[var(--text-secondary)]">
        <span className="text-[var(--text-primary)]">{item.text}</span>
        {item.byName && <> · by {item.byName}</>}
        {" · "}
        {formatDateTime(item.at)}
      </p>
    </li>
  );
}

/**
 * The ticket's full story in one chronological feed - the original message (from
 * ticket.description, never persisted as a Comment of its own - see TicketService.createTicket*),
 * every reply/internal note, and every structural change (status/priority/assignment/attachment),
 * merged and sorted by time. Deliberately one feed rather than separate "Conversation" and
 * "History" sections: the two were showing overlapping information (every comment already has a
 * matching history row) and splitting them apart just meant scrolling between two lists to
 * reconstruct one sequence of events.
 */
export function TicketConversation({
  ticket,
  comments,
  history,
  users,
}: {
  ticket: Ticket;
  comments: Comment[];
  history: TicketHistoryEntry[];
  users: UserSummary[];
}) {
  const items = buildTimeline(ticket, comments, history, users);

  return (
    <ol className="flex min-w-0 flex-col gap-2">
      {items.map((item) => (item.kind === "message" ? <MessageItem key={item.id} item={item} /> : <ActivityItem key={item.id} item={item} />))}
    </ol>
  );
}
