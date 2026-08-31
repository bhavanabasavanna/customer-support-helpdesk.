import type { ReactNode } from "react";

interface DashboardSectionProps {
  title: string;
  subtitle?: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
  noPadding?: boolean;
}

export function DashboardSection({ title, subtitle, action, children, className = "", noPadding }: DashboardSectionProps) {
  return (
    <section
      className={`flex flex-col rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] shadow-[var(--shadow-card)] ${className}`}
    >
      <div className="flex items-center justify-between gap-3 border-b border-[var(--border-card)] px-4 py-2">
        <div>
          <h2 className="text-sm font-semibold text-[var(--text-primary)]">{title}</h2>
          {subtitle && <p className="text-[11px] text-[var(--text-secondary)]">{subtitle}</p>}
        </div>
        {action}
      </div>
      <div className={noPadding ? "flex-1" : "flex-1 p-2.5"}>{children}</div>
    </section>
  );
}
