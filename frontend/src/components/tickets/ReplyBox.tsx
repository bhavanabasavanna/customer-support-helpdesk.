import { Lock, MessageSquare, Send } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import clsx from "clsx";
import { useAuth } from "../../hooks/useAuth";
import { useAddCommentMutation } from "../../hooks/useTickets";
import { Button } from "../common/Button";
import { fieldClasses } from "../common/FormField";

export function ReplyBox({ ticketId }: { ticketId: number }) {
  const { user } = useAuth();
  const [message, setMessage] = useState("");
  const [isInternal, setIsInternal] = useState(false);
  const mutation = useAddCommentMutation(ticketId);

  const canSubmit = Boolean(user) && message.trim().length > 0;

  function handleSubmit() {
    if (!canSubmit || !user) return;
    mutation.mutate(
      { authorId: user.id, message: message.trim(), isInternal },
      {
        onSuccess: () => {
          toast.success(isInternal ? "Internal note added" : "Reply sent");
          setMessage("");
        },
        onError: (err) => {
          toast.error(err instanceof Error ? err.message : "Could not post the comment");
        },
      },
    );
  }

  return (
    <div className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-4 shadow-[var(--shadow-card)]">
      <div className="mb-3 flex flex-wrap items-center gap-2">
        <div className="inline-flex rounded-md bg-[var(--bg-section)] p-1 text-sm font-medium">
          <button
            type="button"
            onClick={() => setIsInternal(false)}
            className={clsx(
              "inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 transition-colors",
              !isInternal
                ? "bg-[var(--av-primary-blue)] text-white shadow-sm"
                : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]",
            )}
          >
            <MessageSquare className="h-3.5 w-3.5" />
            Public reply
          </button>
          <button
            type="button"
            onClick={() => setIsInternal(true)}
            className={clsx(
              "inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 transition-colors",
              isInternal ? "bg-brand-amber/20 text-brand-amber shadow-sm" : "text-[var(--text-secondary)] hover:text-[var(--text-primary)]",
            )}
          >
            <Lock className="h-3.5 w-3.5" />
            Internal note
          </button>
        </div>

        {user && (
          <span className="ml-auto whitespace-nowrap text-xs text-[var(--text-secondary)]">Replying as {user.name}</span>
        )}
      </div>

      <textarea
        value={message}
        onChange={(e) => setMessage(e.target.value)}
        rows={3}
        placeholder={isInternal ? "Add a note visible only to your support team…" : "Write a reply to the customer…"}
        aria-label={isInternal ? "Internal note message" : "Reply message"}
        className={`${fieldClasses()} resize-none`}
      />

      <div className="mt-3 flex items-center justify-between">
        <p className="text-xs text-[var(--text-secondary)]">
          {isInternal ? "Only your team can see internal notes." : "The customer will see this reply."}
        </p>
        <Button size="sm" disabled={!canSubmit} loading={mutation.isPending} onClick={handleSubmit}>
          <Send className="h-3.5 w-3.5" />
          {isInternal ? "Add note" : "Send reply"}
        </Button>
      </div>
    </div>
  );
}
