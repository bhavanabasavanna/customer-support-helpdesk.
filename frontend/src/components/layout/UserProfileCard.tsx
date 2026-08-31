import { useAuth } from "../../hooks/useAuth";
import { titleCase } from "../../lib/format";
import { Avatar } from "../common/Avatar";

export function UserProfileCard({ collapsed }: { collapsed: boolean }) {
  const { user } = useAuth();
  if (!user) return null;

  if (collapsed) {
    return (
      <div className="flex justify-center px-2 py-2" title={`${user.name} · ${titleCase(user.role)}`}>
        <Avatar name={user.name} size="md" />
      </div>
    );
  }

  return (
    <div className="flex items-center gap-2.5 rounded-xl border border-[var(--sidebar-border)] bg-[var(--sidebar-hover-bg)] px-3 py-2">
      <Avatar name={user.name} size="md" />
      <span className="min-w-0 flex-1 leading-tight">
        <span className="block truncate text-sm font-medium text-[var(--sidebar-text)]">{user.name}</span>
        <span className="block truncate text-xs text-[var(--sidebar-text-muted)]">{titleCase(user.role)}</span>
      </span>
      <span className="h-2 w-2 shrink-0 rounded-full bg-brand-green" title="Online" />
    </div>
  );
}
