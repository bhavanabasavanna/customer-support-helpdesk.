import { useEffect, useState } from "react";
import { toast } from "sonner";
import type { NotificationSettings } from "../../api/types";
import { useNotificationSettingsQuery, useUpdateNotificationSettingsMutation } from "../../hooks/useSettings";
import { Button } from "../common/Button";
import { LoadingState } from "../common/LoadingState";

const TOGGLES: { key: keyof NotificationSettings; label: string; description: string }[] = [
  {
    key: "notifyAgentOnAssignment",
    label: "Notify agent on assignment",
    description: "Email an agent when a ticket is assigned to them.",
  },
  {
    key: "notifyCustomerOnTicketCreated",
    label: "Notify customer on ticket created",
    description: "Email the customer a confirmation when their ticket is created.",
  },
  {
    key: "notifyCustomerOnAgentReply",
    label: "Notify customer on agent reply",
    description: "Email the customer when an agent posts a public reply.",
  },
  {
    key: "notifyCustomerOnResolved",
    label: "Notify customer on resolved",
    description: "Email the customer when their ticket is marked resolved.",
  },
  {
    key: "notifyCustomerOnClosed",
    label: "Notify customer on closed",
    description: "Email the customer when their ticket is closed.",
  },
  {
    key: "notifyReporterOnLinkedReport",
    label: "Notify reporter on linked report",
    description: "Email a reporter when their inbound report is linked to an existing ticket for the same issue.",
  },
];

function SwitchToggle({ checked, onChange }: { checked: boolean; onChange: (checked: boolean) => void }) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={() => onChange(!checked)}
      className={`relative h-6 w-11 shrink-0 rounded-full transition-colors duration-150 ${
        checked ? "bg-brand-purple" : "bg-[var(--bg-section)]"
      }`}
    >
      <span
        className={`absolute top-0.5 h-5 w-5 rounded-full bg-white shadow transition-transform duration-150 ${
          checked ? "translate-x-[22px]" : "translate-x-0.5"
        }`}
      />
    </button>
  );
}

export function NotificationSettingsSection() {
  const { data, isLoading } = useNotificationSettingsQuery();
  const mutation = useUpdateNotificationSettingsMutation();

  const [form, setForm] = useState<NotificationSettings | null>(null);

  useEffect(() => {
    if (data) setForm(data);
  }, [data]);

  function toggle(key: keyof NotificationSettings) {
    if (!form) return;
    const next = { ...form, [key]: !form[key] };
    setForm(next);
    mutation.mutate(next, {
      onError: (err) => {
        setForm(form);
        toast.error(err instanceof Error ? err.message : "Could not update the setting");
      },
    });
  }

  if (isLoading || !form) {
    return (
      <div className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-card)]">
        <LoadingState label="Loading notification settings…" />
      </div>
    );
  }

  return (
    <div className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-card)]">
      <h2 className="text-sm font-semibold text-[var(--text-primary)]">Notifications</h2>
      <p className="mt-0.5 text-xs text-[var(--text-secondary)]">Control which automated emails the app sends.</p>

      <div className="mt-4 divide-y divide-[var(--border-card)]">
        {TOGGLES.map(({ key, label, description }) => (
          <div key={key} className="flex items-center justify-between gap-4 py-3.5 first:pt-0 last:pb-0">
            <div>
              <p className="text-sm font-medium text-[var(--text-primary)]">{label}</p>
              <p className="mt-0.5 text-xs text-[var(--text-secondary)]">{description}</p>
            </div>
            <SwitchToggle checked={form[key]} onChange={() => toggle(key)} />
          </div>
        ))}
      </div>

      {mutation.isPending && (
        <div className="mt-2 flex justify-end">
          <Button variant="ghost" size="sm" disabled loading>
            Saving…
          </Button>
        </div>
      )}
    </div>
  );
}
