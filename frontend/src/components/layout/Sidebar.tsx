import { LayoutDashboard, LifeBuoy, ListChecks, LogOut, PanelLeftClose, PanelLeftOpen, PlusCircle, Settings, UserCircle2, Users } from "lucide-react";
import clsx from "clsx";
import { useAuth } from "../../hooks/useAuth";
import { SidebarNavItem } from "./SidebarNavItem";
import { UserProfileCard } from "./UserProfileCard";

interface SidebarProps {
  collapsed: boolean;
  onToggle: () => void;
  mobileOpen: boolean;
  onMobileClose: () => void;
}

const NAV_ITEMS = [
  { to: "/", label: "Dashboard", icon: LayoutDashboard, end: true },
  { to: "/tickets", label: "Tickets", icon: ListChecks, end: false },
  { to: "/my-tickets", label: "My Tickets", icon: UserCircle2, end: true },
  { to: "/tickets/new", label: "Create Ticket", icon: PlusCircle, end: true },
];

export function Sidebar({ collapsed, onToggle, mobileOpen, onMobileClose }: SidebarProps) {
  const { user, logout } = useAuth();
  const navItems =
    user?.role === "ADMIN"
      ? [
          ...NAV_ITEMS,
          { to: "/agents", label: "Agents", icon: Users, end: true },
          { to: "/settings", label: "Settings", icon: Settings, end: true },
        ]
      : NAV_ITEMS;

  return (
    <>
      {/* Mobile backdrop - only rendered/interactive when the drawer is open. */}
      {mobileOpen && (
        <div
          aria-hidden
          onClick={onMobileClose}
          className="fixed inset-0 z-30 bg-black/60 backdrop-blur-sm lg:hidden"
        />
      )}

      <aside
        className={clsx(
          "fixed inset-y-0 left-0 z-40 flex h-full flex-col border-r border-[var(--sidebar-border)] bg-[var(--bg-sidebar)] transition-transform duration-200 lg:relative lg:translate-x-0",
          collapsed ? "lg:w-[68px]" : "lg:w-64",
          "w-64",
          mobileOpen ? "translate-x-0" : "-translate-x-full",
        )}
      >
        <div className={clsx("flex h-16 items-center border-b border-[var(--sidebar-border)]", collapsed ? "lg:justify-center lg:px-2" : "gap-2.5 px-5")}>
          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-[var(--av-primary-blue)] text-white">
            <LifeBuoy className="h-4.5 w-4.5" strokeWidth={2.25} />
          </span>
          <span className={clsx("flex flex-col leading-tight", collapsed && "lg:hidden")}>
            <span className="text-sm font-semibold text-[var(--sidebar-text)]">Helpdesk</span>
            <span className="text-[11px] text-[var(--sidebar-text-muted)]">Support Console</span>
          </span>
        </div>

        <nav className="flex flex-1 flex-col gap-1 overflow-y-auto px-3 py-4">
          {navItems.map((item) => (
            <SidebarNavItem key={item.to} {...item} collapsed={collapsed} onClick={onMobileClose} />
          ))}
        </nav>

        <div className="flex flex-col gap-1 border-t border-[var(--sidebar-border)] p-2">
          <div className={clsx(collapsed && "lg:hidden")}>
            <UserProfileCard collapsed={false} />
          </div>
          <div className={clsx("hidden", collapsed && "lg:block")}>
            <UserProfileCard collapsed />
          </div>

          <button
            onClick={logout}
            className={clsx(
              "flex items-center gap-3 rounded-xl px-3 py-1.5 text-sm font-medium text-[var(--sidebar-text-muted)] transition-colors hover:bg-[var(--sidebar-hover-bg)] hover:text-[var(--sidebar-text)]",
              collapsed && "lg:justify-center lg:px-2",
            )}
            title={collapsed ? "Logout" : undefined}
          >
            <LogOut className="h-4.5 w-4.5 shrink-0" strokeWidth={2} />
            <span className={clsx(collapsed && "lg:hidden")}>Logout</span>
          </button>

          <button
            onClick={onToggle}
            className="hidden w-full items-center justify-center gap-2 rounded-xl px-3 py-1.5 text-xs font-medium text-[var(--sidebar-text-muted)] transition-colors hover:bg-[var(--sidebar-hover-bg)] hover:text-[var(--sidebar-text)] lg:flex"
            aria-label={collapsed ? "Expand sidebar" : "Collapse sidebar"}
          >
            {collapsed ? (
              <PanelLeftOpen className="h-4 w-4" />
            ) : (
              <>
                <PanelLeftClose className="h-4 w-4" />
                Collapse
              </>
            )}
          </button>
        </div>
      </aside>
    </>
  );
}
