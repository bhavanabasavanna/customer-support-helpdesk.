import { Loader2 } from "lucide-react";

export function LoadingState({ label = "Loading…" }: { label?: string }) {
  return (
    <div className="flex flex-col items-center justify-center gap-3 py-16 text-[var(--text-secondary)]">
      <Loader2 className="h-6 w-6 animate-spin text-brand-purple" />
      <p className="text-sm">{label}</p>
    </div>
  );
}
