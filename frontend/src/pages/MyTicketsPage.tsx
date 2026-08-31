import { ListChecks, Search, X } from "lucide-react";
import { useMemo, useState } from "react";
import type { TicketPriority, TicketStatus } from "../api/types";
import { TICKET_PRIORITIES, TICKET_STATUSES } from "../api/types";
import { Button } from "../components/common/Button";
import { EmptyState } from "../components/common/EmptyState";
import { ErrorState } from "../components/common/ErrorState";
import { fieldClasses } from "../components/common/FormField";
import { Select } from "../components/common/Select";
import { TableSkeleton } from "../components/common/Skeleton";
import { Header } from "../components/layout/Header";
import { TicketTable } from "../components/tickets/TicketTable";
import { useAuth } from "../hooks/useAuth";
import { useTicketsQuery } from "../hooks/useTickets";

export function MyTicketsPage() {
  const { user } = useAuth();
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState<TicketStatus | "">("");
  const [priority, setPriority] = useState<TicketPriority | "">("");

  const { data: tickets, isLoading, isError, refetch } = useTicketsQuery({
    assignedAgentId: user?.id,
    status: status || undefined,
    priority: priority || undefined,
  });

  const filtered = useMemo(() => {
    if (!tickets) return [];
    const term = search.trim().toLowerCase();
    if (!term) return tickets;
    return tickets.filter(
      (t) =>
        t.ticketNumber.toLowerCase().includes(term) ||
        t.subject.toLowerCase().includes(term) ||
        t.customer.name.toLowerCase().includes(term),
    );
  }, [tickets, search]);

  const hasActiveFilters = Boolean(status || priority || search);

  function clearFilters() {
    setStatus("");
    setPriority("");
    setSearch("");
  }

  return (
    <>
      <Header
        title="My Tickets"
        description={`Tickets assigned to you${tickets ? ` (${tickets.length})` : ""}.`}
      />

      <div className="flex-1 px-4 py-6 sm:px-6">
        <div className="overflow-hidden rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] shadow-[var(--shadow-card)]">
          <div className="flex flex-wrap items-center gap-3 border-b border-[var(--border-card)] px-5 py-3.5">
            <div className="relative min-w-[220px] flex-1 max-w-sm">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[var(--text-secondary)]" />
              <input
                type="search"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search ticket #, subject, customer…"
                aria-label="Search my tickets"
                className={`${fieldClasses()} pl-9`}
              />
            </div>

            <Select
              aria-label="Filter by status"
              value={status}
              onChange={(value) => setStatus(value as TicketStatus | "")}
              className="w-auto min-w-[150px]"
              options={[
                { value: "", label: "All statuses" },
                ...TICKET_STATUSES.map((s) => ({ value: s, label: s.replaceAll("_", " ") })),
              ]}
            />

            <Select
              aria-label="Filter by priority"
              value={priority}
              onChange={(value) => setPriority(value as TicketPriority | "")}
              className="w-auto min-w-[140px]"
              options={[
                { value: "", label: "All priorities" },
                ...TICKET_PRIORITIES.map((p) => ({ value: p, label: p })),
              ]}
            />

            {hasActiveFilters && (
              <button
                onClick={clearFilters}
                className="inline-flex items-center gap-1 rounded-md px-2.5 py-1.5 text-sm font-medium text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)]"
              >
                <X className="h-3.5 w-3.5" />
                Clear filters
              </button>
            )}
          </div>

          {isLoading ? (
            <TableSkeleton />
          ) : isError ? (
            <div className="p-5">
              <ErrorState onRetry={() => refetch()} />
            </div>
          ) : filtered.length === 0 ? (
            <div className="p-5">
              <EmptyState
                icon={ListChecks}
                title={hasActiveFilters ? "No tickets match your filters" : "No tickets assigned to you"}
                description={
                  hasActiveFilters
                    ? "Try adjusting or clearing your filters."
                    : "Tickets assigned to you will show up here."
                }
                action={
                  hasActiveFilters ? (
                    <Button variant="secondary" size="sm" onClick={clearFilters}>
                      Clear filters
                    </Button>
                  ) : undefined
                }
              />
            </div>
          ) : (
            <TicketTable tickets={filtered} />
          )}
        </div>
      </div>
    </>
  );
}
