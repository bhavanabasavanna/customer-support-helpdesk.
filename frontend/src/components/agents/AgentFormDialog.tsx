import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import { ApiError } from "../../api/client";
import type { Agent, Role } from "../../api/types";
import { useCreateAgentMutation, useUpdateAgentMutation } from "../../hooks/useAgentAdmin";
import { Button } from "../common/Button";
import { FormField, fieldClasses } from "../common/FormField";
import { Select } from "../common/Select";

interface AgentFormDialogProps {
  agent: Agent | null; // null = create mode
  onClose: () => void;
}

export function AgentFormDialog({ agent, onClose }: AgentFormDialogProps) {
  const isEdit = agent !== null;
  const createMutation = useCreateAgentMutation();
  const updateMutation = useUpdateAgentMutation(agent?.id ?? 0);
  const mutation = isEdit ? updateMutation : createMutation;

  const [name, setName] = useState(agent?.name ?? "");
  const [email, setEmail] = useState(agent?.email ?? "");
  const [role, setRole] = useState<Role>(agent?.role ?? "SUPPORT_AGENT");
  const [password, setPassword] = useState("");
  const [errors, setErrors] = useState<{ name?: string; email?: string; password?: string }>({});

  function validate() {
    const next: typeof errors = {};
    if (!name.trim()) next.name = "Name is required.";
    if (!email.trim()) next.email = "Email is required.";
    if (isEdit && password && password.trim().length < 8) next.password = "Password must be at least 8 characters.";
    return next;
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const validationErrors = validate();
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) return;

    if (isEdit) {
      updateMutation.mutate(
        {
          name: name.trim(),
          email: email.trim(),
          role,
          ...(password.trim() ? { password: password.trim() } : {}),
        },
        {
          onSuccess: () => {
            toast.success("Agent updated");
            onClose();
          },
          onError: (err) => toast.error(err instanceof Error ? err.message : "Could not update the agent"),
        },
      );
    } else {
      createMutation.mutate(
        { name: name.trim(), email: email.trim(), role },
        {
          onSuccess: (result) => {
            if (result.invitationEmailSent) {
              toast.success("Agent created — an invitation email has been sent.");
            } else {
              toast.warning(result.emailError ?? "Agent created, but the invitation email could not be sent.");
            }
            onClose();
          },
          onError: (err) => {
            if (err instanceof ApiError && err.fieldErrors) {
              setErrors(err.fieldErrors as typeof errors);
            }
            toast.error(err instanceof Error ? err.message : "Could not create the agent");
          },
        },
      );
    }
  }

  return (
    <div className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm" role="dialog" aria-modal="true">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-popover)]"
      >
        <h2 className="text-sm font-semibold text-[var(--text-primary)]">{isEdit ? "Edit agent" : "Invite agent"}</h2>

        <div className="mt-4 flex flex-col gap-4">
          <FormField label="Name" htmlFor="agent-name" required error={errors.name}>
            <input
              id="agent-name"
              value={name}
              onChange={(e) => setName(e.target.value)}
              className={fieldClasses(Boolean(errors.name))}
            />
          </FormField>

          <FormField label="Email" htmlFor="agent-email" required error={errors.email}>
            <input
              id="agent-email"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className={fieldClasses(Boolean(errors.email))}
            />
          </FormField>

          <FormField label="Role" htmlFor="agent-role" required>
            <Select
              id="agent-role"
              value={role}
              onChange={(value) => setRole(value as Role)}
              options={[
                { value: "SUPPORT_AGENT", label: "Agent" },
                { value: "ADMIN", label: "Admin" },
              ]}
            />
          </FormField>

          {isEdit ? (
            <FormField
              label="New password"
              htmlFor="agent-password"
              error={errors.password}
              helperText="Leave blank to keep the current password."
            >
              <input
                id="agent-password"
                type="password"
                autoComplete="new-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                className={fieldClasses(Boolean(errors.password))}
              />
            </FormField>
          ) : (
            <p className="rounded-md border border-[var(--border-card)] bg-[var(--bg-section)] px-3 py-2.5 text-xs text-[var(--text-secondary)]">
              The agent will receive an email invitation to set their own password.
            </p>
          )}
        </div>

        <div className="mt-6 flex justify-end gap-2">
          <Button type="button" variant="secondary" size="sm" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button type="submit" size="sm" loading={mutation.isPending}>
            {isEdit ? "Save changes" : "Send invitation"}
          </Button>
        </div>
      </form>
    </div>
  );
}
