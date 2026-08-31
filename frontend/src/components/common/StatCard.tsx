import type { LucideIcon } from "lucide-react";

interface StatCardProps {
  label: string;
  value: number;
  icon: LucideIcon;
  accent?: "purple" | "cyan" | "amber" | "red" | "green" | "muted";
  onClick?: () => void;
}

const ACCENTS: Record<NonNullable<StatCardProps["accent"]>, string> = {
  purple: "bg-brand-purple/12 text-brand-purple",
  cyan: "bg-brand-cyan/12 text-brand-cyan",
  amber: "bg-brand-amber/12 text-brand-amber",
  red: "bg-brand-red/12 text-brand-red",
  green: "bg-brand-green/12 text-brand-green",
  muted: "bg-brand-gray/10 text-brand-gray",
};

export function StatCard({ label, value, icon: Icon, accent = "muted", onClick }: StatCardProps) {
  const Wrapper = onClick ? "button" : "div";
  const chip = ACCENTS[accent];
  return (
    <Wrapper
      onClick={onClick}
      className={`flex items-center gap-2.5 rounded-[var(--radius-card)] border border-[var(--border-card)] bg-[var(--bg-card)] p-2.5 shadow-[var(--shadow-card)] transition-all duration-200 ${
        onClick ? "cursor-pointer text-left hover:-translate-y-0.5 hover:border-[var(--border-card-strong)] hover:bg-[var(--bg-card-hover)] hover:shadow-[var(--shadow-card-hover)]" : ""
      }`}
    >
      <span className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg ${chip}`}>
        <Icon className="h-4.5 w-4.5" strokeWidth={2} />
      </span>
      <span className="flex min-w-0 flex-col">
        <span className="text-xl font-semibold leading-tight text-[var(--text-primary)]">{value}</span>
        <span className="truncate text-xs text-[var(--text-secondary)]">{label}</span>
      </span>
    </Wrapper>
  );
}
