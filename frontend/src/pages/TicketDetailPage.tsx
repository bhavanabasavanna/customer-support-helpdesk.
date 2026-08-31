import { ArrowLeft, Mail, MessageSquare } from "lucide-react";
import { useNavigate, useParams } from "react-router-dom";
import { ErrorState } from "../components/common/ErrorState";
import { LinkButton } from "../components/common/LinkButton";
import { LoadingState } from "../components/common/LoadingState";
import { PriorityBadge } from "../components/common/PriorityBadge";
import { SourceBadge } from "../components/common/SourceBadge";
import { StatusBadge } from "../components/common/StatusBadge";
import { Header } from "../components/layout/Header";
import { AttachmentsPanel } from "../components/tickets/AttachmentsPanel";
import { NotificationLog } from "../components/tickets/NotificationLog";
import { ReplyBox } from "../components/tickets/ReplyBox";
import { TicketConversation } from "../components/tickets/TicketConversation";
import { TicketSidePanel } from "../components/tickets/TicketSidePanel";
import { useAttachmentsQuery } from "../hooks/useAttachments";
import { useEmailLogsQuery, useTicketCommentsQuery, useTicketHistoryQuery, useTicketQuery } from "../hooks/useTickets";
import { useUsersQuery } from "../hooks/useUsers";
import { formatDateTime } from "../lib/format";

export function TicketDetailPage() {
  const params = useParams<{ id: string }>();
  const id = Number(params.id);
  const navigate = useNavigate();

  const { data: ticket, isLoading, isError, refetch } = useTicketQuery(id);
  const { data: comments = [], isLoading: loadingComments } = useTicketCommentsQuery(id);
  const { data: history = [], isLoading: loadingHistory } = useTicketHistoryQuery(id);
  const { data: attachments = [], isLoading: loadingAttachments } = useAttachmentsQuery(id);
  const { data: emailLogs = [], isLoading: loadingEmailLogs } = useEmailLogsQuery(id);
  const { data: users = [] } = useUsersQuery();

  if (!Number.isFinite(id)) {
    return (
      <div className="flex-1 p-6">
        <ErrorState message="That ticket link looks invalid." />
      </div>
    );
  }

  if (isLoading) {
    return (
      <>
        <Header title="Loading ticket…" />
        <div className="flex-1 p-6">
          <LoadingState label="Loading ticket details…" />
        </div>
      </>
    );
  }

  if (isError || !ticket) {
    return (
      <>
        <Header title="Ticket not found" />
        <div className="flex-1 p-6">
          <ErrorState
            message="We couldn't find this ticket. It may have been removed, or the link is incorrect."
            onRetry={() => refetch()}
          />
          <div className="mt-4">
            <LinkButton to="/tickets" variant="secondary" size="sm">
              <ArrowLeft className="h-3.5 w-3.5" />
              Back to tickets
            </LinkButton>
          </div>
        </div>
      </>
    );
  }

  return (
    <>
      <Header
        title={ticket.subject}
        description={ticket.ticketNumber}
        actions={
          <button
            onClick={() => navigate("/tickets")}
            className="inline-flex items-center gap-1.5 text-sm font-medium text-[var(--text-secondary)] transition-colors hover:text-[var(--text-primary)]"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to tickets
          </button>
        }
      />

      <div className="flex-1 px-4 py-6 sm:px-6">
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-[minmax(0,1fr)_360px]">
          <div className="flex min-w-0 flex-col gap-5">
            {/* Compact ticket meta - badges already say what the right panel's Status/Priority/
                Source fields say in full-word form, so this is deliberately just the badges plus
                the one thing not shown anywhere else on the page: who opened it and when. */}
            <div className="flex min-w-0 flex-wrap items-center gap-2">
              <SourceBadge source={ticket.source} />
              <PriorityBadge priority={ticket.priority} />
              <StatusBadge status={ticket.status} />
              <span className="ml-auto truncate text-xs text-[var(--text-secondary)]">
                Created by {ticket.customer.name} · {formatDateTime(ticket.createdAt)}
              </span>
            </div>

            <section className="min-w-0">
              <div className="mb-3 flex items-center gap-2 text-sm font-semibold text-[var(--text-primary)]">
                <MessageSquare className="h-4 w-4 text-[var(--text-secondary)]" />
                Conversation
              </div>
              {loadingComments || loadingHistory ? (
                <LoadingState label="Loading conversation…" />
              ) : (
                <TicketConversation ticket={ticket} comments={comments} history={history} users={users} />
              )}
            </section>

            <ReplyBox ticketId={ticket.id} />

            <AttachmentsPanel ticketId={ticket.id} attachments={attachments} loading={loadingAttachments} />

            <section>
              <div className="mb-3 flex items-center gap-2 text-sm font-semibold text-[var(--text-primary)]">
                <Mail className="h-4 w-4 text-[var(--text-secondary)]" />
                Notifications
              </div>
              {loadingEmailLogs ? <LoadingState label="Loading notifications…" /> : <NotificationLog logs={emailLogs} />}
            </section>
          </div>

          <div className="min-w-0">
            <TicketSidePanel ticket={ticket} />
          </div>
        </div>
      </div>
    </>
  );
}
