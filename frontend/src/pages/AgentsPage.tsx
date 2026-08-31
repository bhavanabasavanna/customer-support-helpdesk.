import { Mail, Plus, ShieldCheck, Users, UserRoundX } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router-dom";
import { toast } from "sonner";
import type { Agent, AgentStatus } from "../api/types";
import { AgentFormDialog } from "../components/agents/AgentFormDialog";
import { Avatar } from "../components/common/Avatar";
import { Button } from "../components/common/Button";
import { EmptyState } from "../components/common/EmptyState";
import { ErrorState } from "../components/common/ErrorState";
import { LoadingState } from "../components/common/LoadingState";
import { Header } from "../components/layout/Header";
import { useAgentsQuery, useResendInviteMutation, useUpdateAgentMutation } from "../hooks/useAgentAdmin";
import { formatDate, titleCase } from "../lib/format";

const STATUS_STYLES: Record<AgentStatus, string> = {
  INVITED: "bg-brand-amber/10 text-brand-amber ring-1 ring-inset ring-brand-amber/30",
  ACTIVE: "bg-brand-green/10 text-brand-green ring-1 ring-inset ring-brand-green/30",
  INACTIVE: "bg-[var(--bg-section)] text-[var(--text-secondary)] ring-1 ring-inset ring-[var(--border-card)]",
};

const STATUS_LABELS: Record<AgentStatus, string> = {
  INVITED: "Invited",
  ACTIVE: "Active",
  INACTIVE: "Inactive",
};

function AgentRow({ agent, onEdit }: { agent: Agent; onEdit: (agent: Agent) => void }) {
  const toggleMutation = useUpdateAgentMutation(agent.id);
  const resendMutation = useResendInviteMutation(agent.id);

  function toggleActive() {
    toggleMutation.mutate(
      { active: !agent.active },
      {
        onSuccess: () => toast.success(agent.active ? `${agent.name} deactivated` : `${agent.name} activated`),
        onError: (err) => toast.error(err instanceof Error ? err.message : "Could not update the agent"),
      },
    );
  }

  function resendInvite() {
    resendMutation.mutate(undefined, {
      onSuccess: (result) => {
        if (result.invitationEmailSent) {
          toast.success(`Invitation resent to ${agent.email}`);
        } else {
          toast.warning(result.emailError ?? "Could not send the invitation email.");
        }
      },
      onError: (err) => toast.error(err instanceof Error ? err.message : "Could not resend the invitation"),
    });
  }

  return (
    <tr className="transition-colors hover:bg-[var(--bg-section)]">
      <td className="px-5 py-3.5">
        <div className="flex items-center gap-2.5">
          <Avatar name={agent.name} />
          <div className="leading-tight">
            <p className="text-sm font-medium text-[var(--text-primary)]">{agent.name}</p>
            <p className="text-xs text-[var(--text-secondary)]">{agent.email}</p>
          </div>
        </div>
      </td>
      <td className="px-5 py-3.5 text-sm text-[var(--text-secondary)]">{titleCase(agent.role)}</td>
      <td className="px-5 py-3.5">
        <span className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-medium ${STATUS_STYLES[agent.status]}`}>
          {STATUS_LABELS[agent.status]}
        </span>
      </td>
      <td className="px-5 py-3.5">
        <Link
          to={`/tickets?assignedAgentId=${agent.id}`}
          className="text-sm font-medium text-brand-purple hover:brightness-125"
        >
          {agent.openTicketCount} open
        </Link>
      </td>
      <td className="whitespace-nowrap px-5 py-3.5 text-sm text-[var(--text-secondary)]">{formatDate(agent.createdAt)}</td>
      <td className="px-5 py-3.5 text-right">
        <div className="flex items-center justify-end gap-2">
          <Button variant="secondary" size="sm" onClick={() => onEdit(agent)}>
            Edit
          </Button>
          {agent.status === "INVITED" && (
            <Button variant="secondary" size="sm" loading={resendMutation.isPending} onClick={resendInvite}>
              <Mail className="h-3.5 w-3.5" />
              Resend Invite
            </Button>
          )}
          <Button
            variant={agent.active ? "secondary" : "primary"}
            size="sm"
            loading={toggleMutation.isPending}
            onClick={toggleActive}
          >
            {agent.active ? <UserRoundX className="h-3.5 w-3.5" /> : <ShieldCheck className="h-3.5 w-3.5" />}
            {agent.active ? "Deactivate" : "Activate"}
          </Button>
        </div>
      </td>
    </tr>
  );
}

export function AgentsPage() {
  const { data: agents, isLoading, isError, refetch } = useAgentsQuery();
  const [dialogAgent, setDialogAgent] = useState<Agent | null | undefined>(undefined);

  return (
    <>
      <Header
        title="Agents"
        description="Manage the admins and support agents who work tickets."
        actions={
          <Button onClick={() => setDialogAgent(null)}>
            <Plus className="h-4 w-4" />
            Invite Agent
          </Button>
        }
      />

      <div className="flex-1 px-4 py-6 sm:px-6">
        <div className="overflow-hidden rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] shadow-[var(--shadow-card)]">
          {isLoading ? (
            <div className="p-5">
              <LoadingState label="Loading agents…" />
            </div>
          ) : isError ? (
            <div className="p-5">
              <ErrorState onRetry={() => refetch()} />
            </div>
          ) : !agents || agents.length === 0 ? (
            <div className="p-5">
              <EmptyState
                icon={Users}
                title="No agents yet"
                description="Invite your first agent or admin to start assigning tickets."
                action={
                  <Button size="sm" onClick={() => setDialogAgent(null)}>
                    <Plus className="h-3.5 w-3.5" />
                    Invite Agent
                  </Button>
                }
              />
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[800px] text-left text-sm">
                <thead>
                  <tr className="border-b border-[var(--border-card)] text-xs font-medium uppercase tracking-wide text-[var(--text-secondary)]">
                    <th className="px-5 py-3 font-medium">Name</th>
                    <th className="px-5 py-3 font-medium">Role</th>
                    <th className="px-5 py-3 font-medium">Status</th>
                    <th className="px-5 py-3 font-medium">Open Tickets</th>
                    <th className="px-5 py-3 font-medium">Created</th>
                    <th className="px-5 py-3 font-medium" aria-hidden />
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--border-card)]">
                  {agents.map((agent) => (
                    <AgentRow key={agent.id} agent={agent} onEdit={setDialogAgent} />
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      {dialogAgent !== undefined && <AgentFormDialog agent={dialogAgent} onClose={() => setDialogAgent(undefined)} />}
    </>
  );
}
