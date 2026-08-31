import { Link } from "react-router-dom";
import type { Ticket } from "../../api/types";
import { formatRelative } from "../../lib/format";
import { PriorityBadge } from "../common/PriorityBadge";
import { StatusBadge } from "../common/StatusBadge";

// A deliberately compact, dashboard-only row layout - the shared TicketTable is a full
// multi-column table meant for the Tickets/My Tickets pages and is left untouched so this
// density change never affects those pages.
export function RecentTicketsList({ tickets }: { tickets: Ticket[] }) {
  return (
    <ul className="flex flex-col gap-1">
      {tickets.map((ticket) => (
        <li key={ticket.id}>
          <Link
            to={`/tickets/${ticket.id}`}
            className="flex items-center gap-3 rounded-lg px-2 py-1.5 transition-colors hover:bg-brand-purple/[0.05]"
          >
            <span className="w-[74px] shrink-0 font-mono text-xs font-semibold text-brand-purple">{ticket.ticketNumber}</span>
            <span className="min-w-0 flex-1 truncate text-sm text-[var(--text-primary)]">{ticket.subject}</span>
            <span className="hidden shrink-0 sm:block">
              <PriorityBadge priority={ticket.priority} />
            </span>
            <span className="hidden shrink-0 md:block">
              <StatusBadge status={ticket.status} />
            </span>
            <span className="w-20 shrink-0 truncate text-right text-xs text-[var(--text-secondary)]">
              {ticket.assignedAgent ? ticket.assignedAgent.name : "Unassigned"}
            </span>
            <span className="w-14 shrink-0 text-right text-xs text-[var(--text-secondary)]">
              {formatRelative(ticket.createdAt)}
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}
