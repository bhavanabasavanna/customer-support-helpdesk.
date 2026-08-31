import type { LucideIcon } from "lucide-react";
import clsx from "clsx";
import { NavLink } from "react-router-dom";

interface SidebarNavItemProps {
  to: string;
  label: string;
  icon: LucideIcon;
  end: boolean;
  collapsed: boolean;
  onClick?: () => void;
}

export function SidebarNavItem({ to, label, icon: Icon, end, collapsed, onClick }: SidebarNavItemProps) {
  return (
    <NavLink
      to={to}
      end={end}
      onClick={onClick}
      className={({ isActive }) =>
        clsx(
          "flex items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium transition-colors duration-150",
          collapsed && "justify-center px-2",
          isActive
            ? "bg-[var(--sidebar-active-bg)] text-white"
            : "text-[var(--sidebar-text-muted)] hover:bg-[var(--sidebar-hover-bg)] hover:text-[var(--sidebar-text)]",
        )
      }
      title={collapsed ? label : undefined}
    >
      <Icon className="h-4.5 w-4.5 shrink-0" strokeWidth={2} />
      {!collapsed && <span>{label}</span>}
    </NavLink>
  );
}
