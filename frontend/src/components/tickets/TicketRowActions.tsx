import {
  Check,
  Eye,
  Mail,
  MailOpen,
  MoreHorizontal,
  Pencil,
  RefreshCw,
  Trash2,
  UserPlus,
} from "lucide-react";
import { type MouseEvent, type ReactNode, useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { toast } from "sonner";
import { TICKET_STATUSES } from "../../api/types";
import type { Ticket, TicketStatus } from "../../api/types";
import { useAuth } from "../../hooks/useAuth";
import {
  useAssignTicketMutation,
  useDeleteTicketMutation,
  useUpdateReadStatusMutation,
  useUpdateStatusMutation,
} from "../../hooks/useTickets";
import { useAgents } from "../../hooks/useUsers";
import { titleCase } from "../../lib/format";
import { ConfirmDialog } from "../common/ConfirmDialog";
import { EditTicketDialog } from "./EditTicketDialog";

type MenuKey = "assign" | "status" | "more";

function apiErrorMessage(err: unknown, fallback: string): string {
  return err instanceof Error ? err.message : fallback;
}

function ActionIcon({
  label,
  onClick,
  danger,
  children,
}: {
  label: string;
  onClick: (e: MouseEvent) => void;
  danger?: boolean;
  children: ReactNode;
}) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={onClick}
      className={`inline-flex h-7 w-7 items-center justify-center rounded-md transition-colors ${
        danger
          ? "text-[var(--text-secondary)] hover:bg-brand-red/10 hover:text-brand-red"
          : "text-[var(--text-secondary)] hover:bg-[var(--bg-section)] hover:text-brand-purple"
      }`}
    >
      {children}
    </button>
  );
}

function PopoverPanel({ children }: { children: ReactNode }) {
  return (
    <div
      role="menu"
      className="absolute right-0 top-full z-[var(--z-dropdown)] mt-1 w-52 overflow-hidden rounded-md border border-[var(--border-card)] bg-[var(--bg-card)] py-1 shadow-[var(--shadow-popover)]"
    >
      {children}
    </div>
  );
}

/**
 * Compact, hover-revealed quick actions for one ticket row (see TicketTable). Every handler in
 * here stops propagation so clicking an action never also triggers the row's own
 * navigate-to-detail click - see TicketTable's row onClick.
 */
export function TicketRowActions({ ticket }: { ticket: Ticket }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { data: agents = [] } = useAgents();
  const assignMutation = useAssignTicketMutation(ticket.id);
  const statusMutation = useUpdateStatusMutation(ticket.id);
  const readMutation = useUpdateReadStatusMutation(ticket.id);
  const deleteMutation = useDeleteTicketMutation();

  const [openMenu, setOpenMenu] = useState<MenuKey | null>(null);
  const [pendingClose, setPendingClose] = useState(false);
  const [pendingDelete, setPendingDelete] = useState(false);
  const [editing, setEditing] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!openMenu) return;
    function onDocMouseDown(e: globalThis.MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) setOpenMenu(null);
    }
    function onEscape(e: KeyboardEvent) {
      if (e.key === "Escape") setOpenMenu(null);
    }
    document.addEventListener("mousedown", onDocMouseDown);
    document.addEventListener("keydown", onEscape);
    return () => {
      document.removeEventListener("mousedown", onDocMouseDown);
      document.removeEventListener("keydown", onEscape);
    };
  }, [openMenu]);

  function stop(e: MouseEvent) {
    e.stopPropagation();
  }

  function toggleMenu(e: MouseEvent, menu: MenuKey) {
    stop(e);
    setOpenMenu((current) => (current === menu ? null : menu));
  }

  function applyStatus(status: TicketStatus) {
    statusMutation.mutate(status, {
      onSuccess: () => toast.success(`Status updated to ${titleCase(status)}`),
      onError: (err) => toast.error(apiErrorMessage(err, "Could not update status")),
    });
  }

  function handleStatusSelect(e: MouseEvent, status: TicketStatus) {
    stop(e);
    setOpenMenu(null);
    if (status === "CLOSED" && ticket.status !== "CLOSED") {
      setPendingClose(true);
      return;
    }
    applyStatus(status);
  }

  function handleAssignSelect(e: MouseEvent, agentId: number) {
    stop(e);
    setOpenMenu(null);
    assignMutation.mutate(agentId, {
      onSuccess: (updated) => toast.success(`Assigned to ${updated.assignedAgent?.name ?? "agent"}`),
      onError: (err) => toast.error(apiErrorMessage(err, "Could not assign agent")),
    });
  }

  function handleToggleRead(e: MouseEvent) {
    stop(e);
    const nextRead = !ticket.isRead;
    readMutation.mutate(nextRead, {
      onError: (err) => toast.error(apiErrorMessage(err, "Could not update read status")),
    });
  }

  function handleDelete() {
    deleteMutation.mutate(ticket.id, {
      onSuccess: () => toast.success(`${ticket.ticketNumber} deleted`),
      onError: (err) => toast.error(apiErrorMessage(err, "Could not delete the ticket")),
    });
    setPendingDelete(false);
  }

  const isAdmin = user?.role === "ADMIN";

  return (
    <div
      ref={containerRef}
      onClick={stop}
      className={`flex items-center justify-end gap-0.5 transition-opacity ${
        openMenu || pendingClose || pendingDelete || editing ? "opacity-100" : "opacity-0 group-hover:opacity-100 group-focus-within:opacity-100"
      }`}
    >
      <ActionIcon
        label={`View ${ticket.ticketNumber}`}
        onClick={(e) => {
          stop(e);
          navigate(`/tickets/${ticket.id}`);
        }}
      >
        <Eye className="h-3.5 w-3.5" />
      </ActionIcon>

      <ActionIcon label={ticket.isRead ? "Mark as unread" : "Mark as read"} onClick={handleToggleRead}>
        {ticket.isRead ? <MailOpen className="h-3.5 w-3.5" /> : <Mail className="h-3.5 w-3.5" />}
      </ActionIcon>

      <div className="relative">
        <ActionIcon label="Assign agent" onClick={(e) => toggleMenu(e, "assign")}>
          <UserPlus className="h-3.5 w-3.5" />
        </ActionIcon>
        {openMenu === "assign" && (
          <PopoverPanel>
            {agents.length === 0 ? (
              <p className="px-3 py-2 text-xs text-[var(--text-secondary)]">No agents available</p>
            ) : (
              <ul className="max-h-60 overflow-y-auto">
                {agents.map((agent) => (
                  <li key={agent.id}>
                    <button
                      type="button"
                      onClick={(e) => handleAssignSelect(e, agent.id)}
                      className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-sm text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-section)]"
                    >
                      <span className="truncate">{agent.name}</span>
                      {ticket.assignedAgent?.id === agent.id && <Check className="h-3.5 w-3.5 shrink-0 text-brand-purple" />}
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </PopoverPanel>
        )}
      </div>

      <div className="relative">
        <ActionIcon label="Change status" onClick={(e) => toggleMenu(e, "status")}>
          <RefreshCw className="h-3.5 w-3.5" />
        </ActionIcon>
        {openMenu === "status" && (
          <PopoverPanel>
            <ul>
              {TICKET_STATUSES.map((status) => (
                <li key={status}>
                  <button
                    type="button"
                    onClick={(e) => handleStatusSelect(e, status)}
                    className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-sm text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-section)]"
                  >
                    <span>{titleCase(status)}</span>
                    {ticket.status === status && <Check className="h-3.5 w-3.5 shrink-0 text-brand-purple" />}
                  </button>
                </li>
              ))}
            </ul>
          </PopoverPanel>
        )}
      </div>

      <div className="relative">
        <ActionIcon label="More actions" onClick={(e) => toggleMenu(e, "more")}>
          <MoreHorizontal className="h-3.5 w-3.5" />
        </ActionIcon>
        {openMenu === "more" && (
          <PopoverPanel>
            <button
              type="button"
              onClick={(e) => {
                stop(e);
                setOpenMenu(null);
                setEditing(true);
              }}
              className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-section)]"
            >
              <Pencil className="h-3.5 w-3.5" />
              Edit ticket
            </button>
            {isAdmin && (
              <button
                type="button"
                onClick={(e) => {
                  stop(e);
                  setOpenMenu(null);
                  setPendingDelete(true);
                }}
                className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm text-brand-red transition-colors hover:bg-brand-red/10"
              >
                <Trash2 className="h-3.5 w-3.5" />
                Delete ticket
              </button>
            )}
          </PopoverPanel>
        )}
      </div>

      {editing && <EditTicketDialog ticket={ticket} onClose={() => setEditing(false)} />}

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

      <ConfirmDialog
        open={pendingDelete}
        title={`Delete ${ticket.ticketNumber}?`}
        description="This permanently deletes the ticket, its full conversation, attachments, and activity history. This cannot be undone."
        confirmLabel="Delete ticket"
        loading={deleteMutation.isPending}
        onCancel={() => setPendingDelete(false)}
        onConfirm={handleDelete}
      />
    </div>
  );
}
