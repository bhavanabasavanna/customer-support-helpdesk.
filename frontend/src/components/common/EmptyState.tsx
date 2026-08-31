import type { LucideIcon } from "lucide-react";
import type { ReactNode } from "react";

interface EmptyStateProps {
  icon: LucideIcon;
  title: string;
  description?: string;
  action?: ReactNode;
}

export function EmptyState({ icon: Icon, title, description, action }: EmptyStateProps) {
  return (
    <div className="flex flex-col items-center justify-center gap-2 rounded-[var(--radius-card)] border border-dashed border-[var(--border-card)] bg-[var(--bg-section)]/60 px-6 py-14 text-center">
      <span className="mb-2 flex h-12 w-12 items-center justify-center rounded-full bg-[var(--bg-card)] shadow-[var(--shadow-card)]">
        <Icon className="h-6 w-6 text-[var(--text-secondary)]" strokeWidth={1.75} />
      </span>
      <p className="text-sm font-medium text-[var(--text-primary)]">{title}</p>
      {description && <p className="max-w-sm text-sm text-[var(--text-secondary)]">{description}</p>}
      {action && <div className="mt-3">{action}</div>}
    </div>
  );
}
