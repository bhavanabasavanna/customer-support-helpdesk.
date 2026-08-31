import { Menu } from "lucide-react";
import type { ReactNode } from "react";
import { useMobileNav } from "../../hooks/useMobileNav";
import { NotificationBell } from "./NotificationBell";
import { SearchBar } from "./SearchBar";
import { UserMenu } from "./UserMenu";

interface HeaderProps {
  title: string;
  description?: string;
  actions?: ReactNode;
}

export function Header({ title, description, actions }: HeaderProps) {
  const { openMobileNav } = useMobileNav();

  return (
    <div className="relative z-[var(--z-header)] border-b border-[var(--border-card)] bg-[var(--bg-header)]">
      <div className="relative flex flex-wrap items-center justify-between gap-4 px-4 py-5 sm:px-6">
        <div className="flex min-w-0 items-center gap-3">
          <button
            onClick={openMobileNav}
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)] lg:hidden"
            aria-label="Open navigation"
          >
            <Menu className="h-5 w-5" />
          </button>
          <div className="min-w-0">
            <h1 className="truncate text-xl font-semibold tracking-tight text-[var(--text-primary)]">{title}</h1>
            {description && <p className="mt-1 truncate text-sm text-[var(--text-secondary)]">{description}</p>}
          </div>
        </div>

        <div className="flex shrink-0 items-center gap-3">
          <SearchBar />
          {actions && <div className="flex items-center gap-2">{actions}</div>}
          <NotificationBell />
          <UserMenu />
        </div>
      </div>
    </div>
  );
}
