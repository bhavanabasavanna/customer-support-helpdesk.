import { useState, type ReactNode } from "react";
import { toast } from "sonner";
import { Link } from "react-router-dom";
import { AlertTriangle, CalendarClock, ChevronDown, Inbox, Mail, Tag, UserRound, Users } from "lucide-react";
import type { Ticket, TicketPriority, TicketStatus } from "../../api/types";
import { TICKET_PRIORITIES, TICKET_STATUSES } from "../../api/types";
import { useAssignTicketMutation, useUpdatePriorityMutation, useUpdateStatusMutation } from "../../hooks/useTickets";
import { useAgents } from "../../hooks/useUsers";
import { formatDateTime, formatRelative, titleCase } from "../../lib/format";
import { Avatar } from "../common/Avatar";
import { ConfirmDialog } from "../common/ConfirmDialog";
import { Select } from "../common/Select";
import { SourceBadge } from "../common/SourceBadge";

function ApiErrorMessage(err: unknown, fallback: string) {
  return err instanceof Error ? err.message : fallback;
}

function PanelSection({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="border-b border-[var(--border-card)] px-5 py-4 last:border-b-0">
      <h3 className="mb-2.5 text-xs font-semibold uppercase tracking-wide text-[var(--text-secondary)]">{title}</h3>
      {children}
    </div>
  );
}

export function TicketSidePanel({ ticket }: { ticket: Ticket }) {
  const { data: agents = [] } = useAgents();
  const statusMutation = useUpdateStatusMutation(ticket.id);
  const priorityMutation = useUpdatePriorityMutation(ticket.id);
  const assignMutation = useAssignTicketMutation(ticket.id);
  const [pendingClose, setPendingClose] = useState(false);
  const [reportersExpanded, setReportersExpanded] = useState(false);

  function applyStatus(status: TicketStatus) {
    statusMutation.mutate(status, {
      onSuccess: () => toast.success(`Status updated to ${titleCase(status)}`),
      onError: (err) => toast.error(ApiErrorMessage(err, "Could not update status")),
    });
  }

  function handleStatusChange(value: TicketStatus) {
    if (value === "CLOSED" && ticket.status !== "CLOSED") {
      setPendingClose(true);
      return;
    }
    applyStatus(value);
  }

  function handlePriorityChange(value: TicketPriority) {
    priorityMutation.mutate(value, {
      onSuccess: () => toast.success(`Priority updated to ${titleCase(value)}`),
      onError: (err) => toast.error(ApiErrorMessage(err, "Could not update priority")),
    });
  }

  function handleAssignChange(agentId: number) {
    assignMutation.mutate(agentId, {
      onSuccess: (updated) => toast.success(`Assigned to ${updated.assignedAgent?.name ?? "agent"}`),
      onError: (err) => toast.error(ApiErrorMessage(err, "Could not assign agent")),
    });
  }

  return (
    <div className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] shadow-[var(--shadow-card)]">
      {ticket.possibleDuplicateOfTicketId && (
        <div className="flex items-start gap-2 border-b border-[var(--border-card)] bg-brand-amber/10 px-5 py-3 text-xs text-brand-amber">
          <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
          <span>
            Possible duplicate of{" "}
            <Link to={`/tickets/${ticket.possibleDuplicateOfTicketId}`} className="font-semibold underline underline-offset-2">
              {ticket.possibleDuplicateOfTicketNumber}
            </Link>{" "}
            - flagged automatically for review, not merged.
          </span>
        </div>
      )}

      <PanelSection title="Status">
        <Select
          aria-label="Status"
          value={ticket.status}
          disabled={statusMutation.isPending}
          onChange={(value) => handleStatusChange(value as TicketStatus)}
          options={TICKET_STATUSES.map((s) => ({ value: s, label: titleCase(s) }))}
        />
      </PanelSection>

      <PanelSection title="Priority">
        <Select
          aria-label="Priority"
          value={ticket.priority}
          disabled={priorityMutation.isPending}
          onChange={(value) => handlePriorityChange(value as TicketPriority)}
          options={TICKET_PRIORITIES.map((p) => ({ value: p, label: titleCase(p) }))}
        />
      </PanelSection>

      <PanelSection title="Assigned Agent">
        <Select
          aria-label="Assigned Agent"
          value={ticket.assignedAgent ? String(ticket.assignedAgent.id) : ""}
          disabled={assignMutation.isPending}
          onChange={(value) => value && handleAssignChange(Number(value))}
          options={[
            { value: "", label: agents.length === 0 ? "No agents available" : "Select an agent…", disabled: true },
            ...agents.map((agent) => ({ value: String(agent.id), label: agent.name })),
          ]}
        />
      </PanelSection>

      <PanelSection title="Customer">
        <div className="flex items-center gap-2.5">
          <Avatar name={ticket.customer.name} size="md" />
          <div className="leading-tight">
            <p className="text-sm font-medium text-[var(--text-primary)]">{ticket.customer.name}</p>
            <p className="flex items-center gap-1 text-xs text-[var(--text-secondary)]">
              <Mail className="h-3 w-3" />
              {ticket.customer.email}
            </p>
          </div>
        </div>
      </PanelSection>

      {ticket.additionalReporterCount > 0 && (
        <PanelSection title="Related Reports">
          <button
            type="button"
            onClick={() => setReportersExpanded((v) => !v)}
            className="flex w-full items-center justify-between gap-2 text-left text-sm text-[var(--text-primary)]"
          >
            <span className="flex items-center gap-1.5">
              <Users className="h-3.5 w-3.5 text-[var(--text-secondary)]" />
              {ticket.additionalReporterCount} additional {ticket.additionalReporterCount === 1 ? "reporter" : "reporters"}
            </span>
            <ChevronDown className={`h-3.5 w-3.5 text-[var(--text-secondary)] transition-transform ${reportersExpanded ? "rotate-180" : ""}`} />
          </button>
          {reportersExpanded && (
            <ul className="mt-2.5 flex flex-col gap-2">
              {ticket.additionalReporters.map((reporter) => (
                <li key={reporter.id} className="flex items-center gap-2 rounded-md bg-[var(--bg-section)] px-2.5 py-2">
                  <Avatar name={reporter.name} size="sm" />
                  <div className="min-w-0 leading-tight">
                    <p className="truncate text-xs font-medium text-[var(--text-primary)]">{reporter.name}</p>
                    <p className="truncate text-xs text-[var(--text-secondary)]">{reporter.email}</p>
                  </div>
                  <span className="ml-auto shrink-0 text-[11px] text-[var(--text-secondary)]">{formatRelative(reporter.reportedAt)}</span>
                </li>
              ))}
            </ul>
          )}
        </PanelSection>
      )}

      <PanelSection title="Details">
        <dl className="flex flex-col gap-2.5 text-sm">
          <div className="flex items-center justify-between">
            <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
              <Inbox className="h-3.5 w-3.5" /> Source
            </dt>
            <dd>
              <SourceBadge source={ticket.source} />
            </dd>
          </div>
          <div className="flex items-center justify-between">
            <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
              <Tag className="h-3.5 w-3.5" /> Category
            </dt>
            <dd className="font-medium text-[var(--text-primary)]">{ticket.category ?? "Uncategorized"}</dd>
          </div>
          <div className="flex items-center justify-between">
            <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
              <UserRound className="h-3.5 w-3.5" /> Reported by
            </dt>
            <dd className="font-medium text-[var(--text-primary)]">{ticket.customer.name}</dd>
          </div>
          <div className="flex items-center justify-between">
            <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
              <CalendarClock className="h-3.5 w-3.5" /> Created
            </dt>
            <dd className="font-medium text-[var(--text-primary)]">{formatDateTime(ticket.createdAt)}</dd>
          </div>
          {/* No SLA due-dates yet - the backend has no first-response/resolution-due fields (see
              Ticket entity), so this stays a plain relative age rather than a fabricated SLA countdown. */}
          <div className="flex items-center justify-between">
            <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
              <CalendarClock className="h-3.5 w-3.5" /> Ticket age
            </dt>
            <dd className="font-medium text-[var(--text-primary)]">{formatRelative(ticket.createdAt)}</dd>
          </div>
          <div className="flex items-center justify-between">
            <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
              <CalendarClock className="h-3.5 w-3.5" /> Updated
            </dt>
            <dd className="font-medium text-[var(--text-primary)]">{formatDateTime(ticket.updatedAt)}</dd>
          </div>
          {ticket.resolvedAt && (
            <div className="flex items-center justify-between">
              <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
                <CalendarClock className="h-3.5 w-3.5" /> Resolved
              </dt>
              <dd className="font-medium text-[var(--text-primary)]">{formatDateTime(ticket.resolvedAt)}</dd>
            </div>
          )}
          {ticket.closedAt && (
            <div className="flex items-center justify-between">
              <dt className="flex items-center gap-1.5 text-[var(--text-secondary)]">
                <CalendarClock className="h-3.5 w-3.5" /> Closed
              </dt>
              <dd className="font-medium text-[var(--text-primary)]">{formatDateTime(ticket.closedAt)}</dd>
            </div>
          )}
        </dl>
      </PanelSection>

      <ConfirmDialog
        open={pendingClose}
        title="Close this ticket?"
        description="Closing marks the ticket as fully done. You can still reopen it later by changing its status again."
        confirmLabel="Close ticket"
        loading={statusMutation.isPending}
        onCancel={() => setPendingClose(false)}
        onConfirm={() => {
          applyStatus("CLOSED");
          setPendingClose(false);
        }}
      />
    </div>
  );
}
