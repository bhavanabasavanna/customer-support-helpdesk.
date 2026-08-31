import { ListChecks, Plus } from "lucide-react";
import { useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import type { TicketPriority, TicketSource, TicketStatus } from "../api/types";
import { Button } from "../components/common/Button";
import { EmptyState } from "../components/common/EmptyState";
import { ErrorState } from "../components/common/ErrorState";
import { LinkButton } from "../components/common/LinkButton";
import { TableSkeleton } from "../components/common/Skeleton";
import { Header } from "../components/layout/Header";
import { TicketFilters } from "../components/tickets/TicketFilters";
import { TicketTable } from "../components/tickets/TicketTable";
import { useTicketsQuery } from "../hooks/useTickets";
import { useAgents } from "../hooks/useUsers";

export function TicketListPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  // Seeded once from ?search=... so the header's global SearchBar can land here with a query
  // pre-filled; the field itself stays local (not URL-synced) exactly as it already was.
  const [search, setSearch] = useState(() => searchParams.get("search") ?? "");

  const status = (searchParams.get("status") as TicketStatus | null) ?? "";
  const priority = (searchParams.get("priority") as TicketPriority | null) ?? "";
  const assignedAgentIdParam = searchParams.get("assignedAgentId");
  const assignedAgentId = assignedAgentIdParam ? Number(assignedAgentIdParam) : "";
  const source = (searchParams.get("source") as TicketSource | null) ?? "";

  const { data: agents = [] } = useAgents();
  const { data: tickets, isLoading, isError, refetch } = useTicketsQuery({
    status: status || undefined,
    priority: priority || undefined,
    assignedAgentId: assignedAgentId || undefined,
    source: source || undefined,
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

  function updateParam(key: string, value: string) {
    const next = new URLSearchParams(searchParams);
    if (value) next.set(key, value);
    else next.delete(key);
    setSearchParams(next);
  }

  const hasActiveFilters = Boolean(status || priority || assignedAgentId || source || search);

  function clearFilters() {
    setSearchParams({});
    setSearch("");
  }

  return (
    <>
      <Header
        title="Tickets"
        description="Search, filter, and manage every support ticket."
        actions={
          <LinkButton to="/tickets/new">
            <Plus className="h-4 w-4" />
            Create Ticket
          </LinkButton>
        }
      />

      <div className="flex-1 px-4 py-6 sm:px-6">
        <div className="overflow-hidden rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] shadow-[var(--shadow-card)]">
          <TicketFilters
            search={search}
            onSearchChange={setSearch}
            status={status}
            onStatusChange={(v) => updateParam("status", v)}
            priority={priority}
            onPriorityChange={(v) => updateParam("priority", v)}
            assignedAgentId={assignedAgentId}
            onAssignedAgentChange={(v) => updateParam("assignedAgentId", v ? String(v) : "")}
            source={source}
            onSourceChange={(v) => updateParam("source", v)}
            agents={agents}
            onClear={clearFilters}
            hasActiveFilters={hasActiveFilters}
          />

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
                title={hasActiveFilters ? "No tickets match your filters" : "No tickets yet"}
                description={
                  hasActiveFilters
                    ? "Try adjusting or clearing your filters."
                    : "Create your first ticket to get started."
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
