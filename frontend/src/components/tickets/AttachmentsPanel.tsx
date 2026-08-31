import { Paperclip } from "lucide-react";
import type { Attachment } from "../../api/types";
import { LoadingState } from "../common/LoadingState";
import { AttachmentList } from "./AttachmentList";
import { AttachmentUploader } from "./AttachmentUploader";

/**
 * One attachments section instead of two: previously the upload dropzone and the file list were
 * separate components, so an empty ticket showed both "drag and drop" AND a second "no
 * attachments yet" box for the same fact. AttachmentList now renders nothing when there are no
 * files (see its own comment), so the uploader's dropzone is the only "there's nothing here yet"
 * affordance - and it stays available below the list once files exist, so uploading more is
 * still one drop/click away.
 */
export function AttachmentsPanel({
  ticketId,
  attachments,
  loading,
}: {
  ticketId: number;
  attachments: Attachment[];
  loading: boolean;
}) {
  return (
    <section>
      <div className="mb-3 flex items-center gap-2 text-sm font-semibold text-[var(--text-primary)]">
        <Paperclip className="h-4 w-4 text-[var(--text-secondary)]" />
        Attachments
        {!loading && <span className="text-xs font-normal text-[var(--text-secondary)]">({attachments.length})</span>}
      </div>
      <div className="flex flex-col gap-3">
        {loading ? <LoadingState label="Loading attachments…" /> : <AttachmentList ticketId={ticketId} attachments={attachments} />}
        <AttachmentUploader ticketId={ticketId} />
      </div>
    </section>
  );
}
