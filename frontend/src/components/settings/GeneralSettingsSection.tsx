import { useEffect, useState, type FormEvent } from "react";
import { toast } from "sonner";
import type { GeneralSettings } from "../../api/types";
import { useGeneralSettingsQuery, useUpdateGeneralSettingsMutation } from "../../hooks/useSettings";
import { Button } from "../common/Button";
import { FormField, fieldClasses } from "../common/FormField";
import { LoadingState } from "../common/LoadingState";
import { Select } from "../common/Select";

const FALLBACK_TIMEZONES = [
  "UTC",
  "America/New_York",
  "America/Chicago",
  "America/Denver",
  "America/Los_Angeles",
  "Europe/London",
  "Europe/Berlin",
  "Asia/Kolkata",
  "Asia/Singapore",
  "Asia/Tokyo",
  "Australia/Sydney",
];

function timezoneOptions() {
  let zones = FALLBACK_TIMEZONES;
  try {
    const supported = (Intl as unknown as { supportedValuesOf?: (key: string) => string[] }).supportedValuesOf?.(
      "timeZone",
    );
    if (supported && supported.length > 0) zones = supported;
  } catch {
    // Fall through to the fallback list assigned above.
  }
  // "UTC" is the backend's seeded default but ICU's supportedValuesOf("timeZone") omits the
  // bare "UTC" alias on some platforms - always offer it explicitly so the default never renders
  // as a blank/unselected dropdown.
  return zones.includes("UTC") ? zones : ["UTC", ...zones];
}

const TIMEZONE_OPTIONS = timezoneOptions().map((tz) => ({ value: tz, label: tz }));

export function GeneralSettingsSection() {
  const { data, isLoading } = useGeneralSettingsQuery();
  const mutation = useUpdateGeneralSettingsMutation();

  const [form, setForm] = useState<GeneralSettings | null>(null);

  useEffect(() => {
    if (data) setForm(data);
  }, [data]);

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (!form) return;
    mutation.mutate(form, {
      onSuccess: () => toast.success("General settings saved"),
      onError: (err) => toast.error(err instanceof Error ? err.message : "Could not save settings"),
    });
  }

  if (isLoading || !form) {
    return (
      <div className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-card)]">
        <LoadingState label="Loading general settings…" />
      </div>
    );
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-card)]"
    >
      <h2 className="text-sm font-semibold text-[var(--text-primary)]">General</h2>
      <p className="mt-0.5 text-xs text-[var(--text-secondary)]">Basic identity shown to customers and agents.</p>

      <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
        <FormField label="Support Desk Name" htmlFor="support-desk-name" required>
          <input
            id="support-desk-name"
            value={form.supportDeskName}
            onChange={(e) => setForm({ ...form, supportDeskName: e.target.value })}
            className={fieldClasses()}
          />
        </FormField>

        <FormField label="Organization Name" htmlFor="organization-name" required>
          <input
            id="organization-name"
            value={form.organizationName}
            onChange={(e) => setForm({ ...form, organizationName: e.target.value })}
            className={fieldClasses()}
          />
        </FormField>

        <FormField label="Support Email" htmlFor="support-email" helperText="Shown to customers as the reply-to address.">
          <input
            id="support-email"
            type="email"
            value={form.supportEmail ?? ""}
            onChange={(e) => setForm({ ...form, supportEmail: e.target.value || null })}
            className={fieldClasses()}
          />
        </FormField>

        <FormField label="Default Timezone" htmlFor="default-timezone" required>
          <Select
            id="default-timezone"
            value={form.defaultTimezone}
            onChange={(value) => setForm({ ...form, defaultTimezone: value })}
            options={TIMEZONE_OPTIONS}
          />
        </FormField>
      </div>

      <div className="mt-5 flex justify-end">
        <Button type="submit" size="sm" loading={mutation.isPending}>
          Save changes
        </Button>
      </div>
    </form>
  );
}
