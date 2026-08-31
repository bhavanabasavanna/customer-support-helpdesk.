import { ChevronRight } from "lucide-react";
import { Link } from "react-router-dom";
import type { Ticket } from "../../api/types";
import { formatDate } from "../../lib/format";
import { Avatar } from "../common/Avatar";
import { PriorityBadge } from "../common/PriorityBadge";
import { SourceBadge } from "../common/SourceBadge";
import { StatusBadge } from "../common/StatusBadge";

export function TicketTable({ tickets }: { tickets: Ticket[] }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[900px] text-left text-sm">
        <thead>
          <tr className="border-b border-[var(--border-card)] text-xs font-medium uppercase tracking-wide text-[var(--text-secondary)]">
            <th className="px-5 py-3 font-medium">Ticket</th>
            <th className="px-5 py-3 font-medium">Customer</th>
            <th className="px-5 py-3 font-medium">Priority</th>
            <th className="px-5 py-3 font-medium">Status</th>
            <th className="px-5 py-3 font-medium">Agent</th>
            <th className="px-5 py-3 font-medium">Created</th>
            <th className="px-5 py-3 font-medium" aria-hidden />
          </tr>
        </thead>
        <tbody className="divide-y divide-[var(--border-card)]">
          {tickets.map((ticket) => (
            <tr key={ticket.id} className="group transition-colors hover:bg-brand-purple/[0.05]">
              <td className="max-w-[340px] px-5 py-3.5">
                <Link to={`/tickets/${ticket.id}`} className="block focus-visible:outline-none">
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-xs font-semibold text-brand-purple">
                      {ticket.ticketNumber}
                    </span>
                    <SourceBadge source={ticket.source} />
                  </div>
                  <span className="mt-0.5 block truncate text-sm font-medium text-[var(--text-primary)]">
                    {ticket.subject}
                  </span>
                </Link>
              </td>
              <td className="px-5 py-3.5">
                <div className="flex items-center gap-2">
                  <Avatar name={ticket.customer.name} />
                  <span className="text-sm text-[var(--text-primary)]">{ticket.customer.name}</span>
                </div>
              </td>
              <td className="px-5 py-3.5">
                <PriorityBadge priority={ticket.priority} />
              </td>
              <td className="px-5 py-3.5">
                <StatusBadge status={ticket.status} />
              </td>
              <td className="px-5 py-3.5">
                {ticket.assignedAgent ? (
                  <div className="flex items-center gap-2">
                    <Avatar name={ticket.assignedAgent.name} />
                    <span className="text-sm text-[var(--text-primary)]">{ticket.assignedAgent.name}</span>
                  </div>
                ) : (
                  <span className="text-sm text-[var(--text-secondary)]">Unassigned</span>
                )}
              </td>
              <td className="whitespace-nowrap px-5 py-3.5 text-sm text-[var(--text-secondary)]">
                {formatDate(ticket.createdAt)}
              </td>
              <td className="px-5 py-3.5 text-right">
                <Link
                  to={`/tickets/${ticket.id}`}
                  aria-label={`View ${ticket.ticketNumber}`}
                  className="inline-flex h-8 w-8 items-center justify-center rounded-md text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)]"
                >
                  <ChevronRight className="h-4 w-4" />
                </Link>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
