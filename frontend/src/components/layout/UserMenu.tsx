import { ChevronDown, LogOut } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Avatar } from "../common/Avatar";
import { useAuth } from "../../hooks/useAuth";
import { titleCase } from "../../lib/format";

export function UserMenu() {
  const { user, logout } = useAuth();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    function handleClickOutside(e: MouseEvent) {
      if (ref.current && !ref.current.contains(e.target as Node)) {
        setOpen(false);
      }
    }
    function handleEscape(e: KeyboardEvent) {
      if (e.key === "Escape") setOpen(false);
    }
    document.addEventListener("mousedown", handleClickOutside);
    document.addEventListener("keydown", handleEscape);
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
      document.removeEventListener("keydown", handleEscape);
    };
  }, []);

  if (!user) return null;

  return (
    <div className="relative" ref={ref}>
      <button
        onClick={() => setOpen((v) => !v)}
        className="flex items-center gap-2 rounded-lg px-2 py-1.5 text-sm transition-colors hover:bg-[var(--bg-section)]"
        aria-haspopup="menu"
        aria-expanded={open}
      >
        <Avatar name={user.name} size="md" />
        <span className="hidden text-left leading-tight sm:block">
          <span className="block text-sm font-medium text-[var(--text-primary)]">{user.name}</span>
          <span className="block text-xs text-[var(--text-secondary)]">{titleCase(user.role)}</span>
        </span>
        <ChevronDown className="h-3.5 w-3.5 text-[var(--text-secondary)]" />
      </button>

      {open && (
        <div
          role="menu"
          className="absolute right-0 z-[var(--z-dropdown)] mt-2 w-48 rounded-lg border border-[var(--border-card)] bg-[var(--bg-card)] py-1 shadow-[var(--shadow-popover)]"
        >
          <div className="border-b border-[var(--border-card)] px-3 py-2">
            <p className="truncate text-sm font-medium text-[var(--text-primary)]">{user.name}</p>
            <p className="truncate text-xs text-[var(--text-secondary)]">{user.email}</p>
          </div>
          <button
            role="menuitem"
            onClick={logout}
            className="flex w-full items-center gap-2 px-3 py-2 text-sm text-[var(--text-secondary)] transition-colors hover:bg-brand-purple/[0.08] hover:text-[var(--text-primary)]"
          >
            <LogOut className="h-3.5 w-3.5" />
            Logout
          </button>
        </div>
      )}
    </div>
  );
}
