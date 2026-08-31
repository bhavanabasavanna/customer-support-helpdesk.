import { useNavigate } from "react-router-dom";
import type { Ticket } from "../../api/types";
import { formatRelative, formatDateTime } from "../../lib/format";
import { PriorityBadge } from "../common/PriorityBadge";
import { SourceBadge } from "../common/SourceBadge";
import { StatusBadge } from "../common/StatusBadge";
import { TicketRowActions } from "./TicketRowActions";

/**
 * The one shared ticket-row list used by both the Tickets and My Tickets pages - a compact,
 * Zoho Desk-style row rather than a heavy card/table: subtle separators, no per-row borders or
 * shadows, quick actions revealed on hover/focus instead of shown permanently (see
 * TicketRowActions). Clicking anywhere on the row opens the ticket; every action inside
 * TicketRowActions stops propagation so it never also triggers that navigation.
 *
 * No per-row avatars (unlike the ticket detail side panel) - deliberately trimmed to keep every
 * required column (including the 5 always-present action icons) fitting a normal laptop width
 * without horizontal scrolling; Customer/Agent are still shown as plain names, nothing is hidden.
 */
export function TicketTable({ tickets }: { tickets: Ticket[] }) {
  const navigate = useNavigate();

  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[760px] text-left text-sm">
        <thead>
          <tr className="border-b border-[var(--border-card)] text-[11px] font-medium uppercase tracking-wide text-[var(--text-secondary)]">
            <th className="px-3 py-2.5 font-medium">Ticket</th>
            <th className="px-3 py-2.5 font-medium">Customer</th>
            <th className="px-3 py-2.5 font-medium">Priority</th>
            <th className="px-3 py-2.5 font-medium">Status</th>
            <th className="hidden px-3 py-2.5 font-medium lg:table-cell">Agent</th>
            <th className="px-3 py-2.5 font-medium">Last activity</th>
            <th className="px-3 py-2.5 font-medium" aria-hidden />
          </tr>
        </thead>
        <tbody className="divide-y divide-[var(--border-card)]">
          {tickets.map((ticket) => (
            <tr
              key={ticket.id}
              tabIndex={0}
              onClick={() => navigate(`/tickets/${ticket.id}`)}
              onKeyDown={(e) => {
                if (e.key === "Enter") navigate(`/tickets/${ticket.id}`);
              }}
              className="group cursor-pointer transition-colors hover:bg-[var(--bg-section)] focus-visible:outline-none focus-visible:bg-[var(--bg-section)]"
            >
              <td className="max-w-[240px] px-3 py-2.5">
                <div className="flex items-center gap-1.5">
                  {!ticket.isRead && <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-brand-purple" aria-label="Unread" />}
                  <span className="font-mono text-[11px] font-semibold text-brand-purple">{ticket.ticketNumber}</span>
                  <SourceBadge source={ticket.source} />
                </div>
                <p
                  title={ticket.subject}
                  className={`mt-0.5 truncate text-sm text-[var(--text-primary)] ${ticket.isRead ? "font-medium" : "font-semibold"}`}
                >
                  {ticket.subject}
                </p>
              </td>
              <td className="max-w-[140px] px-3 py-2.5">
                <span className="block truncate text-sm text-[var(--text-primary)]">{ticket.customer.name}</span>
              </td>
              <td className="px-3 py-2.5">
                <PriorityBadge priority={ticket.priority} />
              </td>
              <td className="px-3 py-2.5">
                <StatusBadge status={ticket.status} />
              </td>
              <td className="hidden max-w-[140px] px-3 py-2.5 lg:table-cell">
                {ticket.assignedAgent ? (
                  <span className="block truncate text-sm text-[var(--text-primary)]">{ticket.assignedAgent.name}</span>
                ) : (
                  <span className="text-sm text-[var(--text-secondary)]">Unassigned</span>
                )}
              </td>
              <td className="whitespace-nowrap px-3 py-2.5 text-sm text-[var(--text-secondary)]" title={formatDateTime(ticket.updatedAt)}>
                {formatRelative(ticket.updatedAt)}
              </td>
              <td className="px-2 py-2.5">
                <TicketRowActions ticket={ticket} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
