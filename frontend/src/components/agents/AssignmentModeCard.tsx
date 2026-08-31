import { Shuffle, UserCheck } from "lucide-react";
import { toast } from "sonner";
import type { AssignmentMode } from "../../api/types";
import { useAssignmentSettingsQuery, useUpdateAssignmentSettingsMutation } from "../../hooks/useAssignmentSettings";
import { LoadingState } from "../common/LoadingState";

const OPTIONS: { mode: AssignmentMode; label: string; description: string; icon: typeof UserCheck }[] = [
  {
    mode: "MANUAL",
    label: "Manual",
    description: "New tickets stay unassigned until a manager assigns them.",
    icon: UserCheck,
  },
  {
    mode: "ROUND_ROBIN",
    label: "Round robin",
    description: "New tickets are distributed automatically across active agents in turn.",
    icon: Shuffle,
  },
];

export function AssignmentModeCard() {
  const { data: settings, isLoading } = useAssignmentSettingsQuery();
  const mutation = useUpdateAssignmentSettingsMutation();

  function handleSelect(mode: AssignmentMode) {
    if (mode === settings?.mode) return;
    mutation.mutate(mode, {
      onSuccess: () => toast.success(`Assignment mode set to ${mode === "ROUND_ROBIN" ? "round robin" : "manual"}`),
      onError: (err) => toast.error(err instanceof Error ? err.message : "Could not update assignment mode"),
    });
  }

  return (
    <div className="mb-5 rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-card)]">
      <h2 className="text-sm font-semibold text-[var(--text-primary)]">Ticket assignment mode</h2>
      <p className="mt-0.5 text-xs text-[var(--text-secondary)]">Controls how newly created tickets get their initial assignee.</p>

      {isLoading ? (
        <div className="mt-4">
          <LoadingState label="Loading settings…" />
        </div>
      ) : (
        <div className="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
          {OPTIONS.map(({ mode, label, description, icon: Icon }) => {
            const selected = settings?.mode === mode;
            return (
              <button
                key={mode}
                type="button"
                disabled={mutation.isPending}
                onClick={() => handleSelect(mode)}
                className={`flex items-start gap-3 rounded-lg border p-3.5 text-left transition-all duration-150 disabled:cursor-not-allowed ${
                  selected
                    ? "border-brand-purple/40 bg-brand-purple/10 ring-1 ring-inset ring-brand-purple/30"
                    : "border-[var(--border-card)] hover:bg-[var(--bg-section)]"
                }`}
              >
                <span
                  className={`mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-full ${
                    selected ? "bg-brand-purple/20 text-brand-purple" : "bg-[var(--bg-section)] text-[var(--text-secondary)]"
                  }`}
                >
                  <Icon className="h-4 w-4" />
                </span>
                <span>
                  <span className="block text-sm font-medium text-[var(--text-primary)]">{label}</span>
                  <span className="mt-0.5 block text-xs text-[var(--text-secondary)]">{description}</span>
                </span>
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}
