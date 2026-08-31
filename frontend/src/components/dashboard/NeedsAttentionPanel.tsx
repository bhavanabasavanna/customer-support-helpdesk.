import { CheckCircle2 } from "lucide-react";
import { Link } from "react-router-dom";
import type { Ticket, TicketPriority } from "../../api/types";
import { PriorityBadge } from "../common/PriorityBadge";
import { EmptyState } from "../common/EmptyState";

const BORDER_BY_PRIORITY: Record<TicketPriority, string> = {
  CRITICAL: "border-l-brand-red",
  HIGH: "border-l-brand-violet",
  MEDIUM: "border-l-brand-amber",
  LOW: "border-l-[var(--border-card-strong)]",
};

export function NeedsAttentionPanel({ tickets }: { tickets: Ticket[] }) {
  if (tickets.length === 0) {
    return <EmptyState icon={CheckCircle2} title="All caught up" description="Nothing urgent needs attention right now." />;
  }

  return (
    <ul className="flex flex-col gap-1.5">
      {tickets.map((ticket) => (
        <li key={ticket.id}>
          <Link
            to={`/tickets/${ticket.id}`}
            className={`block rounded-lg border-l-[3px] bg-[var(--bg-card)] px-3 py-2 transition-colors hover:bg-[var(--bg-section)] ${BORDER_BY_PRIORITY[ticket.priority]}`}
          >
            <div className="flex items-center justify-between gap-2">
              <span className="font-mono text-xs font-semibold text-brand-purple">{ticket.ticketNumber}</span>
              <PriorityBadge priority={ticket.priority} />
            </div>
            <span className="block truncate text-sm text-[var(--text-primary)]">{ticket.subject}</span>
            <span className="block truncate text-xs text-[var(--text-secondary)]">
              {ticket.assignedAgent ? `Assigned to ${ticket.assignedAgent.name}` : "Unassigned"}
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}
