import { Activity, AlertTriangle, Archive, CheckCircle2, CircleDot, Inbox, UserCheck } from "lucide-react";
import { useMemo } from "react";
import { Link, useNavigate } from "react-router-dom";
import type { Ticket, TicketStatus } from "../api/types";
import { TICKET_PRIORITIES, TICKET_STATUSES } from "../api/types";
import { DashboardSection } from "../components/dashboard/DashboardSection";
import { NeedsAttentionPanel } from "../components/dashboard/NeedsAttentionPanel";
import { RecentTicketsList } from "../components/dashboard/RecentTicketsList";
import { StatusDonutChart } from "../components/dashboard/StatusDonutChart";
import { EmptyState } from "../components/common/EmptyState";
import { ErrorState } from "../components/common/ErrorState";
import { LoadingState } from "../components/common/LoadingState";
import { StatCard } from "../components/common/StatCard";
import { Header } from "../components/layout/Header";
import { useTicketsQuery } from "../hooks/useTickets";
import { titleCase } from "../lib/format";
import { PRIORITY_DOT } from "../lib/badgeStyles";

function isUnresolved(ticket: Ticket) {
  return ticket.status !== "RESOLVED" && ticket.status !== "CLOSED";
}

export function DashboardPage() {
  const { data: tickets, isLoading, isError, refetch } = useTicketsQuery({});
  const navigate = useNavigate();

  const stats = useMemo(() => {
    const list = tickets ?? [];
    const byStatus = (s: TicketStatus) => list.filter((t) => t.status === s).length;
    return {
      total: list.length,
      open: byStatus("OPEN"),
      assigned: byStatus("ASSIGNED"),
      inProgress: byStatus("IN_PROGRESS"),
      critical: list.filter((t) => t.priority === "CRITICAL").length,
      resolved: byStatus("RESOLVED"),
      closed: byStatus("CLOSED"),
    };
  }, [tickets]);

  const recent = useMemo(
    () => [...(tickets ?? [])].sort((a, b) => b.createdAt.localeCompare(a.createdAt)).slice(0, 5),
    [tickets],
  );

  const needsAttention = useMemo(
    () =>
      (tickets ?? [])
        .filter((t) => isUnresolved(t) && (t.priority === "CRITICAL" || t.priority === "HIGH" || !t.assignedAgent))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt))
        .slice(0, 4),
    [tickets],
  );

  const statusBreakdown = useMemo(
    () => TICKET_STATUSES.map((status) => ({ status, count: (tickets ?? []).filter((t) => t.status === status).length })),
    [tickets],
  );

  const priorityBreakdown = useMemo(
    () =>
      TICKET_PRIORITIES.map((priority) => ({
        priority,
        count: (tickets ?? []).filter((t) => t.priority === priority).length,
      })),
    [tickets],
  );

  const priorityTotal = stats.total || 1;

  return (
    <>
      <Header title="Dashboard" description="A live snapshot of your support queue." />
      <div className="flex-1 overflow-y-auto px-4 py-2 sm:px-6">
        {isLoading ? (
          <LoadingState label="Loading dashboard…" />
        ) : isError ? (
          <ErrorState onRetry={() => refetch()} />
        ) : (
          <div className="flex flex-col gap-2 xl:h-full">
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 xl:grid-cols-7">
              <StatCard label="Total Tickets" value={stats.total} icon={Inbox} accent="purple" onClick={() => navigate("/tickets")} />
              <StatCard label="Open" value={stats.open} icon={CircleDot} accent="cyan" onClick={() => navigate("/tickets?status=OPEN")} />
              <StatCard label="Assigned" value={stats.assigned} icon={UserCheck} accent="purple" onClick={() => navigate("/tickets?status=ASSIGNED")} />
              <StatCard label="In Progress" value={stats.inProgress} icon={Activity} accent="amber" onClick={() => navigate("/tickets?status=IN_PROGRESS")} />
              <StatCard label="Critical" value={stats.critical} icon={AlertTriangle} accent="red" onClick={() => navigate("/tickets?priority=CRITICAL")} />
              <StatCard label="Resolved" value={stats.resolved} icon={CheckCircle2} accent="green" onClick={() => navigate("/tickets?status=RESOLVED")} />
              <StatCard label="Closed" value={stats.closed} icon={Archive} accent="muted" onClick={() => navigate("/tickets?status=CLOSED")} />
            </div>

            <div className="grid grid-cols-1 gap-3 lg:grid-cols-3 xl:flex-1">
              <DashboardSection
                title="Recent tickets"
                className="lg:col-span-2"
                noPadding
                action={
                  <Link to="/tickets" className="text-xs font-medium text-brand-purple hover:brightness-125">
                    View all tickets →
                  </Link>
                }
              >
                {recent.length === 0 ? (
                  <div className="p-4">
                    <EmptyState icon={Inbox} title="No tickets yet" description="Newly created tickets will show up here." />
                  </div>
                ) : (
                  <div className="p-2">
                    <RecentTicketsList tickets={recent} />
                  </div>
                )}
              </DashboardSection>

              <DashboardSection title="Needs Attention" subtitle="Unassigned, high, or critical open tickets">
                <NeedsAttentionPanel tickets={needsAttention} />
              </DashboardSection>
            </div>

            <div className="grid grid-cols-1 gap-3 md:grid-cols-2 xl:flex-1">
              <DashboardSection title="Tickets by Status">
                <StatusDonutChart data={statusBreakdown} />
              </DashboardSection>

              <DashboardSection title="Priority overview">
                <div className="flex h-full flex-col justify-center gap-1.5">
                  {priorityBreakdown.map(({ priority, count }) => (
                    <div key={priority} className="flex items-center gap-3">
                      <span className="w-24 shrink-0 text-xs text-[var(--text-secondary)]">{titleCase(priority)}</span>
                      <div className="h-1.5 flex-1 overflow-hidden rounded-full bg-[var(--bg-section)]">
                        <div
                          className={`h-full rounded-full ${PRIORITY_DOT[priority]}`}
                          style={{ width: `${(count / priorityTotal) * 100}%` }}
                        />
                      </div>
                      <span className="w-6 shrink-0 text-right text-xs font-medium text-[var(--text-primary)]">{count}</span>
                    </div>
                  ))}
                </div>
              </DashboardSection>
            </div>
          </div>
        )}
      </div>
    </>
  );
}
