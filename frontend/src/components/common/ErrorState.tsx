import { AlertCircle, RotateCw } from "lucide-react";

interface ErrorStateProps {
  message?: string;
  onRetry?: () => void;
}

export function ErrorState({ message = "Something went wrong while loading data.", onRetry }: ErrorStateProps) {
  return (
    <div className="flex flex-col items-center justify-center gap-3 rounded-[var(--radius-card)] border border-brand-red/30 bg-brand-red/5 px-6 py-14 text-center">
      <span className="flex h-12 w-12 items-center justify-center rounded-full bg-[var(--bg-card)] shadow-[var(--shadow-card)]">
        <AlertCircle className="h-6 w-6 text-brand-red" strokeWidth={1.75} />
      </span>
      <p className="max-w-sm text-sm font-medium text-brand-red">{message}</p>
      {onRetry && (
        <button
          onClick={onRetry}
          className="mt-1 inline-flex items-center gap-1.5 rounded-md border border-brand-red/30 bg-[var(--bg-card)] px-3 py-1.5 text-sm font-medium text-brand-red transition-colors hover:bg-brand-red/10"
        >
          <RotateCw className="h-3.5 w-3.5" />
          Try again
        </button>
      )}
    </div>
  );
}
