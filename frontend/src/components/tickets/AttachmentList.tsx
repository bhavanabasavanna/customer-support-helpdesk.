import { Download, File, FileImage, FileSpreadsheet, FileText, Trash2 } from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { attachmentsApi } from "../../api/attachments";
import { ApiError } from "../../api/client";
import type { Attachment } from "../../api/types";
import { useDeleteAttachmentMutation } from "../../hooks/useAttachments";
import { formatDateTime, formatFileSize } from "../../lib/format";
import { ConfirmDialog } from "../common/ConfirmDialog";

const ICONS_BY_CONTENT_TYPE: Record<string, LucideIcon> = {
  "application/pdf": FileText,
  "text/plain": FileText,
  "application/vnd.openxmlformats-officedocument.wordprocessingml.document": FileText,
  "image/png": FileImage,
  "image/jpeg": FileImage,
  "text/csv": FileSpreadsheet,
  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet": FileSpreadsheet,
};

export function AttachmentList({ ticketId, attachments }: { ticketId: number; attachments: Attachment[] }) {
  const [pendingDelete, setPendingDelete] = useState<Attachment | null>(null);
  const deleteMutation = useDeleteAttachmentMutation(ticketId);

  // No empty state here by design - AttachmentsPanel renders AttachmentUploader's own dropzone
  // as the "nothing here yet" affordance, so this list simply contributes nothing when empty
  // rather than stacking a second, redundant "no attachments" box above it.
  if (attachments.length === 0) {
    return null;
  }

  function confirmDelete() {
    if (!pendingDelete) return;
    deleteMutation.mutate(pendingDelete.id, {
      onSuccess: () => {
        toast.success(`"${pendingDelete.fileName}" removed`);
        setPendingDelete(null);
      },
      onError: (err) => {
        toast.error(err instanceof ApiError ? err.message : "Could not remove the attachment");
        setPendingDelete(null);
      },
    });
  }

  return (
    <>
      <ul className="flex flex-col gap-2">
        {attachments.map((attachment) => {
          const Icon = ICONS_BY_CONTENT_TYPE[attachment.contentType] ?? File;
          return (
            <li
              key={attachment.id}
              className="flex items-center gap-3 rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-3 shadow-[var(--shadow-card)]"
            >
              <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-[var(--bg-section)] text-[var(--text-secondary)]">
                <Icon className="h-4 w-4" />
              </span>
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-medium text-[var(--text-primary)]">{attachment.fileName}</p>
                <p className="text-xs text-[var(--text-secondary)]">
                  {formatFileSize(attachment.fileSize)} · {formatDateTime(attachment.createdAt)}
                  {attachment.uploadedBy && <> · {attachment.uploadedBy.name}</>}
                </p>
              </div>
              <a
                href={attachmentsApi.downloadUrl(ticketId, attachment.id)}
                aria-label={`Download ${attachment.fileName}`}
                className="inline-flex h-8 w-8 items-center justify-center rounded-md text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-section)] hover:text-brand-purple"
              >
                <Download className="h-4 w-4" />
              </a>
              <button
                onClick={() => setPendingDelete(attachment)}
                aria-label={`Delete ${attachment.fileName}`}
                className="inline-flex h-8 w-8 items-center justify-center rounded-md text-[var(--text-secondary)] transition-colors hover:bg-brand-red/10 hover:text-brand-red"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </li>
          );
        })}
      </ul>

      <ConfirmDialog
        open={pendingDelete !== null}
        title="Delete this attachment?"
        description={`"${pendingDelete?.fileName}" will be permanently removed from this ticket.`}
        confirmLabel="Delete"
        loading={deleteMutation.isPending}
        onCancel={() => setPendingDelete(null)}
        onConfirm={confirmDelete}
      />
    </>
  );
}
