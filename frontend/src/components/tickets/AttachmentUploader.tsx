import { FileUp, Paperclip, UploadCloud, X } from "lucide-react";
import { useRef, useState, type DragEvent } from "react";
import { toast } from "sonner";
import { ApiError } from "../../api/client";
import { ALLOWED_ATTACHMENT_TYPES, DEFAULT_MAX_ATTACHMENT_SIZE_BYTES } from "../../api/types";
import { useUploadAttachmentMutation } from "../../hooks/useAttachments";
import { useUsersQuery } from "../../hooks/useUsers";
import { formatFileSize } from "../../lib/format";
import { Button } from "../common/Button";
import { Select } from "../common/Select";

const ACCEPTED_EXTENSIONS = ".pdf,.png,.jpg,.jpeg,.txt,.csv,.docx,.xlsx";

export function AttachmentUploader({ ticketId }: { ticketId: number }) {
  const { data: users } = useUsersQuery();
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [uploadedByUserId, setUploadedByUserId] = useState<number | "">("");
  const [progress, setProgress] = useState(0);
  const [dragActive, setDragActive] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const mutation = useUploadAttachmentMutation(ticketId);

  function validateAndSelect(file: File) {
    if (!ALLOWED_ATTACHMENT_TYPES[file.type]) {
      toast.error(`"${file.name}" isn't a supported file type. Allowed: PDF, PNG, JPG, TXT, CSV, DOCX, XLSX.`);
      return;
    }
    if (file.size > DEFAULT_MAX_ATTACHMENT_SIZE_BYTES) {
      toast.error(`"${file.name}" is larger than the ${formatFileSize(DEFAULT_MAX_ATTACHMENT_SIZE_BYTES)} limit.`);
      return;
    }
    setSelectedFile(file);
  }

  function handleDrop(e: DragEvent) {
    e.preventDefault();
    setDragActive(false);
    const file = e.dataTransfer.files?.[0];
    if (file) validateAndSelect(file);
  }

  function handleUpload() {
    if (!selectedFile) return;
    setProgress(0);
    mutation.mutate(
      { file: selectedFile, uploadedByUserId: uploadedByUserId || undefined, onProgress: setProgress },
      {
        onSuccess: () => {
          toast.success(`"${selectedFile.name}" uploaded`);
          setSelectedFile(null);
          setProgress(0);
          if (inputRef.current) inputRef.current.value = "";
        },
        onError: (err) => {
          toast.error(err instanceof ApiError ? err.message : "Upload failed. Please try again.");
        },
      },
    );
  }

  if (selectedFile) {
    return (
      <div className="rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-4">
        <div className="flex items-center gap-3">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-brand-purple/15 text-brand-purple">
            <Paperclip className="h-4 w-4" />
          </span>
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-medium text-[var(--text-primary)]">{selectedFile.name}</p>
            <p className="text-xs text-[var(--text-secondary)]">{formatFileSize(selectedFile.size)}</p>
          </div>
          {!mutation.isPending && (
            <button
              onClick={() => setSelectedFile(null)}
              aria-label="Remove selected file"
              className="rounded-md p-1.5 text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)]"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        {mutation.isPending ? (
          <div className="mt-3">
            <div className="h-1.5 w-full overflow-hidden rounded-full bg-[var(--bg-section)]">
              <div className="h-full rounded-full bg-[var(--av-primary-blue)] transition-all" style={{ width: `${progress}%` }} />
            </div>
            <p className="mt-1.5 text-xs text-[var(--text-secondary)]">Uploading… {progress}%</p>
          </div>
        ) : (
          <div className="mt-3 flex items-center gap-2">
            <Select
              aria-label="Uploaded by"
              value={uploadedByUserId === "" ? "" : String(uploadedByUserId)}
              onChange={(value) => setUploadedByUserId(value ? Number(value) : "")}
              className="w-auto min-w-[160px] py-1.5 text-xs"
              options={[
                { value: "", label: "Uploaded by…" },
                ...(users ?? []).map((u) => ({ value: String(u.id), label: u.name })),
              ]}
            />
            <Button size="sm" className="ml-auto" onClick={handleUpload}>
              <UploadCloud className="h-3.5 w-3.5" />
              Upload
            </Button>
          </div>
        )}
      </div>
    );
  }

  return (
    <div
      onDragOver={(e) => {
        e.preventDefault();
        setDragActive(true);
      }}
      onDragLeave={() => setDragActive(false)}
      onDrop={handleDrop}
      onClick={() => inputRef.current?.click()}
      role="button"
      tabIndex={0}
      onKeyDown={(e) => {
        if (e.key === "Enter" || e.key === " ") inputRef.current?.click();
      }}
      className={`flex cursor-pointer flex-col items-center justify-center gap-2 rounded-[var(--radius-card)] border-2 border-dashed px-6 py-8 text-center transition-colors ${
        dragActive ? "border-brand-purple/50 bg-brand-purple/10" : "border-[var(--border-card)] bg-[var(--bg-card)] hover:bg-[var(--bg-section)]"
      }`}
    >
      <span className="flex h-10 w-10 items-center justify-center rounded-full bg-[var(--bg-card)] shadow-[var(--shadow-card)]">
        <FileUp className="h-5 w-5 text-[var(--text-secondary)]" />
      </span>
      <p className="text-sm font-medium text-[var(--text-primary)]">Drag and drop a file, or click to browse</p>
      <p className="text-xs text-[var(--text-secondary)]">
        PDF, PNG, JPG, TXT, CSV, DOCX, XLSX — up to {formatFileSize(DEFAULT_MAX_ATTACHMENT_SIZE_BYTES)}
      </p>
      <input
        ref={inputRef}
        type="file"
        accept={ACCEPTED_EXTENSIONS}
        className="hidden"
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) validateAndSelect(file);
        }}
      />
    </div>
  );
}
