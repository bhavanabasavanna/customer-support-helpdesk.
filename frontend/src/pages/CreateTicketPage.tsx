import { ArrowLeft, CheckCircle2 } from "lucide-react";
import { useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { toast } from "sonner";
import { ApiError } from "../api/client";
import { TICKET_PRIORITIES } from "../api/types";
import type { TicketPriority } from "../api/types";
import { Button } from "../components/common/Button";
import { FormField, fieldClasses } from "../components/common/FormField";
import { LinkButton } from "../components/common/LinkButton";
import { Select } from "../components/common/Select";
import { Header } from "../components/layout/Header";
import { useCreateTicketMutation } from "../hooks/useTickets";
import { titleCase } from "../lib/format";

interface FormErrors {
  subject?: string;
  description?: string;
  requesterEmail?: string;
  priority?: string;
}

export function CreateTicketPage() {
  const navigate = useNavigate();
  const mutation = useCreateTicketMutation();

  const [subject, setSubject] = useState("");
  const [description, setDescription] = useState("");
  const [requesterName, setRequesterName] = useState("");
  const [requesterEmail, setRequesterEmail] = useState("");
  const [category, setCategory] = useState("");
  const [priority, setPriority] = useState<TicketPriority | "">("");
  const [errors, setErrors] = useState<FormErrors>({});

  function validate(): FormErrors {
    const next: FormErrors = {};
    if (!subject.trim()) next.subject = "Subject is required.";
    if (!description.trim()) next.description = "Description is required.";
    if (!requesterEmail.trim()) next.requesterEmail = "Requester email is required.";
    else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(requesterEmail.trim())) {
      next.requesterEmail = "Enter a valid email address.";
    }
    if (!priority) next.priority = "Choose a priority level.";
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
        requesterEmail: requesterEmail.trim(),
        requesterName: requesterName.trim() || undefined,
        priority: priority as TicketPriority,
        category: category.trim() || undefined,
      },
      {
        onSuccess: (ticket) => {
          toast.success(`Ticket ${ticket.ticketNumber} created`, { icon: <CheckCircle2 className="h-4 w-4" /> });
          navigate(`/tickets/${ticket.id}`);
        },
        onError: (err) => {
          if (err instanceof ApiError && err.fieldErrors) {
            setErrors(err.fieldErrors as FormErrors);
          }
          toast.error(err instanceof Error ? err.message : "Could not create the ticket");
        },
      },
    );
  }

  return (
    <>
      <Header
        title="Create Ticket"
        description="Log a new support request on behalf of a customer."
        actions={
          <LinkButton to="/tickets" variant="secondary" size="sm">
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to tickets
          </LinkButton>
        }
      />

      <div className="flex-1 px-4 py-6 sm:px-6">
        <form
          onSubmit={handleSubmit}
          className="max-w-2xl rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-6 shadow-[var(--shadow-card)]"
        >
          <div className="flex flex-col gap-5">
            <FormField label="Subject" htmlFor="subject" required error={errors.subject}>
              <input
                id="subject"
                value={subject}
                onChange={(e) => {
                  setSubject(e.target.value);
                  if (errors.subject) setErrors((prev) => ({ ...prev, subject: undefined }));
                }}
                placeholder="Short summary of the issue"
                className={fieldClasses(Boolean(errors.subject))}
              />
            </FormField>

            <FormField
              label="Description"
              htmlFor="description"
              required
              error={errors.description}
              helperText="Include steps to reproduce or any relevant context."
            >
              <textarea
                id="description"
                value={description}
                onChange={(e) => {
                  setDescription(e.target.value);
                  if (errors.description) setErrors((prev) => ({ ...prev, description: undefined }));
                }}
                rows={5}
                placeholder="Describe what's happening in detail…"
                className={`${fieldClasses(Boolean(errors.description))} resize-none`}
              />
            </FormField>

            <div className="grid grid-cols-1 gap-5 sm:grid-cols-2">
              <FormField label="Requester name" htmlFor="requesterName" helperText="Optional if the requester is already known.">
                <input
                  id="requesterName"
                  value={requesterName}
                  onChange={(e) => setRequesterName(e.target.value)}
                  placeholder="Jane Doe"
                  className={fieldClasses()}
                />
              </FormField>

              <FormField
                label="Requester email"
                htmlFor="requesterEmail"
                required
                error={errors.requesterEmail}
                helperText="An existing customer is matched by email; a new one is created automatically."
              >
                <input
                  id="requesterEmail"
                  type="email"
                  value={requesterEmail}
                  onChange={(e) => {
                    setRequesterEmail(e.target.value);
                    if (errors.requesterEmail) setErrors((prev) => ({ ...prev, requesterEmail: undefined }));
                  }}
                  placeholder="jane.doe@example.com"
                  className={fieldClasses(Boolean(errors.requesterEmail))}
                />
              </FormField>
            </div>

            <div className="grid grid-cols-1 gap-5 sm:grid-cols-2">
              <FormField label="Priority" htmlFor="priority" required error={errors.priority}>
                <Select
                  id="priority"
                  value={priority}
                  onChange={(value) => {
                    setPriority(value as TicketPriority);
                    if (errors.priority) setErrors((prev) => ({ ...prev, priority: undefined }));
                  }}
                  hasError={Boolean(errors.priority)}
                  options={[
                    { value: "", label: "Select priority…" },
                    ...TICKET_PRIORITIES.map((p) => ({ value: p, label: titleCase(p) })),
                  ]}
                />
              </FormField>

              <FormField label="Category" htmlFor="category" helperText="Optional — helps with triage and reporting later.">
                <input
                  id="category"
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                  placeholder="e.g. Billing, Account Access, Feature Request"
                  className={fieldClasses()}
                />
              </FormField>
            </div>
          </div>

          <div className="mt-6 flex items-center justify-end gap-2 border-t border-[var(--border-card)] pt-5">
            <LinkButton to="/tickets" variant="secondary" size="sm">
              Cancel
            </LinkButton>
            <Button type="submit" loading={mutation.isPending}>
              Create Ticket
            </Button>
          </div>
        </form>
      </div>
    </>
  );
}
