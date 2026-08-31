import { Bell, CheckCircle2, Inbox, UserCog } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import type { AppNotification, NotificationType } from "../../api/types";
import { useMarkNotificationReadMutation, useNotificationsQuery } from "../../hooks/useNotifications";
import { formatRelative } from "../../lib/format";

const ICON_BY_TYPE: Record<NotificationType, typeof Bell> = {
  NEW_TICKET: Inbox,
  ASSIGNED: UserCog,
  AUTO_ASSIGNED: UserCog,
};

export function NotificationBell() {
  const { data: notifications = [] } = useNotificationsQuery();
  const markReadMutation = useMarkNotificationReadMutation();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  const unreadCount = notifications.filter((n) => !n.isRead).length;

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

  function handleSelect(notification: AppNotification) {
    if (!notification.isRead) {
      markReadMutation.mutate(notification.id);
    }
    setOpen(false);
    if (notification.ticketId) {
      navigate(`/tickets/${notification.ticketId}`);
    }
  }

  return (
    <div className="relative" ref={ref}>
      <button
        onClick={() => setOpen((v) => !v)}
        className="relative flex h-9 w-9 items-center justify-center rounded-lg text-[var(--text-secondary)] transition-colors hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)]"
        aria-label={unreadCount > 0 ? `${unreadCount} unread notifications` : "Notifications"}
        aria-haspopup="menu"
        aria-expanded={open}
      >
        <Bell className="h-4.5 w-4.5" strokeWidth={2} />
        {unreadCount > 0 && (
          <span className="absolute right-1 top-1 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-brand-purple px-1 text-[10px] font-semibold text-white">
            {unreadCount > 9 ? "9+" : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div
          role="menu"
          className="absolute right-0 z-[var(--z-dropdown)] mt-2 w-80 rounded-lg border border-[var(--border-card)] bg-[var(--bg-card)] shadow-[var(--shadow-popover)]"
        >
          <div className="border-b border-[var(--border-card)] px-3 py-2.5">
            <p className="text-sm font-semibold text-[var(--text-primary)]">Notifications</p>
          </div>
          {notifications.length === 0 ? (
            <div className="flex flex-col items-center gap-2 px-4 py-8 text-center">
              <CheckCircle2 className="h-5 w-5 text-[var(--text-secondary)]" />
              <p className="text-sm text-[var(--text-secondary)]">You're all caught up.</p>
            </div>
          ) : (
            <ul className="max-h-96 divide-y divide-[var(--border-card)] overflow-y-auto">
              {notifications.map((notification) => {
                const Icon = ICON_BY_TYPE[notification.type];
                return (
                  <li key={notification.id}>
                    <button
                      onClick={() => handleSelect(notification)}
                      className={`flex w-full items-start gap-2.5 px-3 py-3 text-left transition-colors hover:bg-brand-purple/[0.08] ${
                        notification.isRead ? "" : "bg-brand-purple/10"
                      }`}
                    >
                      <span className="mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-[var(--bg-section)] text-[var(--text-secondary)]">
                        <Icon className="h-3.5 w-3.5" />
                      </span>
                      <span className="min-w-0 flex-1">
                        <span className="flex items-center gap-1.5">
                          <span className="truncate text-sm font-medium text-[var(--text-primary)]">{notification.title}</span>
                          {!notification.isRead && <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-brand-purple" />}
                        </span>
                        <span className="mt-0.5 block truncate text-xs text-[var(--text-secondary)]">{notification.message}</span>
                        <span className="mt-0.5 block text-[11px] text-[var(--text-secondary)]">{formatRelative(notification.createdAt)}</span>
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
