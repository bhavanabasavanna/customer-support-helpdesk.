import { Search, X } from "lucide-react";
import { TICKET_PRIORITIES, TICKET_SOURCES, TICKET_STATUSES } from "../../api/types";
import type { TicketPriority, TicketSource, TicketStatus, UserSummary } from "../../api/types";
import { titleCase } from "../../lib/format";
import { fieldClasses } from "../common/FormField";
import { Select } from "../common/Select";

interface TicketFiltersProps {
  search: string;
  onSearchChange: (value: string) => void;
  status: TicketStatus | "";
  onStatusChange: (value: TicketStatus | "") => void;
  priority: TicketPriority | "";
  onPriorityChange: (value: TicketPriority | "") => void;
  assignedAgentId: number | "";
  onAssignedAgentChange: (value: number | "") => void;
  source: TicketSource | "";
  onSourceChange: (value: TicketSource | "") => void;
  agents: UserSummary[];
  onClear: () => void;
  hasActiveFilters: boolean;
}

export function TicketFilters({
  search,
  onSearchChange,
  status,
  onStatusChange,
  priority,
  onPriorityChange,
  assignedAgentId,
  onAssignedAgentChange,
  source,
  onSourceChange,
  agents,
  onClear,
  hasActiveFilters,
}: TicketFiltersProps) {
  return (
    <div className="flex flex-wrap items-center gap-2 border-b border-[var(--border-card)] px-4 py-2.5">
      <div className="relative min-w-[200px] flex-1 max-w-xs">
        <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-[var(--text-secondary)]" />
        <input
          type="search"
          value={search}
          onChange={(e) => onSearchChange(e.target.value)}
          placeholder="Search ticket #, subject, customer…"
          aria-label="Search tickets"
          className={`${fieldClasses()} pl-8`}
        />
      </div>

      <Select
        aria-label="Filter by status"
        value={status}
        onChange={(value) => onStatusChange(value as TicketStatus | "")}
        className="w-auto min-w-[130px]"
        options={[
          { value: "", label: "All statuses" },
          ...TICKET_STATUSES.map((s) => ({ value: s, label: titleCase(s) })),
        ]}
      />

      <Select
        aria-label="Filter by priority"
        value={priority}
        onChange={(value) => onPriorityChange(value as TicketPriority | "")}
        className="w-auto min-w-[120px]"
        options={[
          { value: "", label: "All priorities" },
          ...TICKET_PRIORITIES.map((p) => ({ value: p, label: titleCase(p) })),
        ]}
      />

      <Select
        aria-label="Filter by assigned agent"
        value={assignedAgentId === "" ? "" : String(assignedAgentId)}
        onChange={(value) => onAssignedAgentChange(value ? Number(value) : "")}
        className="w-auto min-w-[140px]"
        options={[
          { value: "", label: "All agents" },
          ...agents.map((agent) => ({ value: String(agent.id), label: agent.name })),
        ]}
      />

      <Select
        aria-label="Filter by source"
        value={source}
        onChange={(value) => onSourceChange(value as TicketSource | "")}
        className="w-auto min-w-[110px]"
        options={[
          { value: "", label: "All sources" },
          ...TICKET_SOURCES.map((s) => ({ value: s, label: titleCase(s) })),
        ]}
      />

      {hasActiveFilters && (
        <button
          onClick={onClear}
          className="inline-flex items-center gap-1 rounded-md px-2 py-1.5 text-sm font-medium text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)]"
        >
          <X className="h-3.5 w-3.5" />
          Clear
        </button>
      )}
    </div>
  );
}
