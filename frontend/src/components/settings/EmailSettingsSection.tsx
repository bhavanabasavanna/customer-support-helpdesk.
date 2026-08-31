import { useEmailSettingsQuery } from "../../hooks/useSettings";
import { LoadingState } from "../common/LoadingState";

function Row({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-center justify-between gap-4 border-b border-[var(--border-card)] py-3 last:border-b-0">
      <span className="text-sm text-[var(--text-secondary)]">{label}</span>
      <span className="text-sm font-medium text-[var(--text-primary)]">{value}</span>
    </div>
  );
}

export function EmailSettingsSection() {
  const { data, isLoading } = useEmailSettingsQuery();

  return (
    <div className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-card)]">
      <h2 className="text-sm font-semibold text-[var(--text-primary)]">Email</h2>
      <p className="mt-0.5 text-xs text-[var(--text-secondary)]">
        Read-only status of the connected mailbox. Credentials are configured via environment variables and are
        never shown here.
      </p>

      {isLoading || !data ? (
        <div className="mt-4">
          <LoadingState label="Loading email status…" />
        </div>
      ) : (
        <div className="mt-4">
          <Row label="Mail Provider" value={data.provider} />
          <Row label="Support Mailbox" value={data.supportMailbox ?? "Not configured"} />
          <Row label="Polling Status" value={data.configured ? "Enabled" : "Not configured"} />
          <Row label="Polling Interval" value={`${Math.round(data.pollIntervalMs / 1000)}s`} />
        </div>
      )}
    </div>
  );
}
