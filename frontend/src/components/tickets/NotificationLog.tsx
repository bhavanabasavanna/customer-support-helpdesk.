import { AlertCircle, CheckCircle2, Clock, Mail } from "lucide-react";
import type { EmailLogEntry, EmailStatus } from "../../api/types";
import { formatDateTime } from "../../lib/format";
import { EmptyState } from "../common/EmptyState";

const STATUS_STYLES: Record<EmailStatus, string> = {
  SENT: "bg-brand-green/10 text-brand-green ring-1 ring-inset ring-brand-green/30",
  FAILED: "bg-brand-red/10 text-brand-red ring-1 ring-inset ring-brand-red/30",
  PENDING: "bg-[var(--bg-section)] text-[var(--text-secondary)] ring-1 ring-inset ring-[var(--border-card)]",
};

const STATUS_ICONS: Record<EmailStatus, typeof CheckCircle2> = {
  SENT: CheckCircle2,
  FAILED: AlertCircle,
  PENDING: Clock,
};

const STATUS_LABELS: Record<EmailStatus, string> = {
  SENT: "Notification sent",
  FAILED: "Email notification failed",
  PENDING: "Sending…",
};

export function NotificationLog({ logs }: { logs: EmailLogEntry[] }) {
  if (logs.length === 0) {
    return (
      <EmptyState
        icon={Mail}
        title="No notifications yet"
        description="Emails triggered by this ticket's activity will be listed here."
      />
    );
  }

  return (
    <ul className="flex flex-col gap-2">
      {logs.map((log) => {
        const Icon = STATUS_ICONS[log.status];
        return (
          <li
            key={log.id}
            className="flex items-start gap-3 rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-3 shadow-[var(--shadow-card)]"
          >
            <Icon
              className={`mt-0.5 h-4 w-4 shrink-0 ${
                log.status === "SENT" ? "text-brand-green" : log.status === "FAILED" ? "text-brand-red" : "text-[var(--text-secondary)]"
              }`}
            />
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center gap-2">
                <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium ${STATUS_STYLES[log.status]}`}>
                  {STATUS_LABELS[log.status]}
                </span>
                <span className="text-xs text-[var(--text-secondary)]">to {log.recipientEmail}</span>
              </div>
              <p className="mt-1 truncate text-sm text-[var(--text-primary)]">{log.subject}</p>
              {log.status === "FAILED" && log.errorMessage && (
                <p className="mt-0.5 text-xs text-brand-red">{log.errorMessage}</p>
              )}
              <p className="mt-0.5 text-xs text-[var(--text-secondary)]">{formatDateTime(log.createdAt)}</p>
            </div>
          </li>
        );
      })}
    </ul>
  );
}
