import { useState, type FormEvent } from "react";
import { toast } from "sonner";
import type { Ticket } from "../../api/types";
import { useUpdateTicketMutation } from "../../hooks/useTickets";
import { Button } from "../common/Button";
import { FormField, fieldClasses } from "../common/FormField";

interface EditTicketDialogProps {
  ticket: Ticket;
  onClose: () => void;
}

/**
 * A lightweight "quick edit" for subject/description/category only - status, priority, and
 * assignment already have their own dedicated quick actions (see TicketRowActions), so this
 * doesn't duplicate those controls. The backend's PUT still requires the full ticket shape, so
 * priority/status/assignedAgentId are resubmitted unchanged from the ticket passed in.
 */
export function EditTicketDialog({ ticket, onClose }: EditTicketDialogProps) {
  const mutation = useUpdateTicketMutation(ticket.id);
  const [subject, setSubject] = useState(ticket.subject);
  const [description, setDescription] = useState(ticket.description);
  const [category, setCategory] = useState(ticket.category ?? "");
  const [errors, setErrors] = useState<{ subject?: string; description?: string }>({});

  function validate() {
    const next: typeof errors = {};
    if (!subject.trim()) next.subject = "Subject is required.";
    if (!description.trim()) next.description = "Description is required.";
    return next;
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const validationErrors = validate();
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) return;

    mutation.mutate(
      {
        subject: subject.trim(),
        description: description.trim(),
        category: category.trim() || null,
        priority: ticket.priority,
        status: ticket.status,
        assignedAgentId: ticket.assignedAgent?.id ?? null,
      },
      {
        onSuccess: () => {
          toast.success("Ticket updated");
          onClose();
        },
        onError: (err) => toast.error(err instanceof Error ? err.message : "Could not update the ticket"),
      },
    );
  }

  return (
    <div
      className="fixed inset-0 z-[var(--z-modal)] flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      onClick={(e) => e.stopPropagation()}
    >
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-lg rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-5 shadow-[var(--shadow-popover)]"
      >
        <h2 className="text-sm font-semibold text-[var(--text-primary)]">Edit {ticket.ticketNumber}</h2>

        <div className="mt-4 flex flex-col gap-4">
          <FormField label="Subject" htmlFor="edit-ticket-subject" required error={errors.subject}>
            <input
              id="edit-ticket-subject"
              value={subject}
              onChange={(e) => setSubject(e.target.value)}
              className={fieldClasses(Boolean(errors.subject))}
            />
          </FormField>

          <FormField label="Description" htmlFor="edit-ticket-description" required error={errors.description}>
            <textarea
              id="edit-ticket-description"
              rows={5}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              className={fieldClasses(Boolean(errors.description))}
            />
          </FormField>

          <FormField label="Category" htmlFor="edit-ticket-category" helperText="Optional">
            <input
              id="edit-ticket-category"
              value={category}
              onChange={(e) => setCategory(e.target.value)}
              className={fieldClasses()}
            />
          </FormField>
        </div>

        <div className="mt-6 flex justify-end gap-2">
          <Button type="button" variant="secondary" size="sm" onClick={onClose} disabled={mutation.isPending}>
            Cancel
          </Button>
          <Button type="submit" size="sm" loading={mutation.isPending}>
            Save changes
          </Button>
        </div>
      </form>
    </div>
  );
}
