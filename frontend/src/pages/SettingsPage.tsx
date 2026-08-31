import { Bell, Mail, Settings as SettingsIcon, Shuffle } from "lucide-react";
import { useState } from "react";
import clsx from "clsx";
import { AssignmentModeCard } from "../components/agents/AssignmentModeCard";
import { Header } from "../components/layout/Header";
import { EmailSettingsSection } from "../components/settings/EmailSettingsSection";
import { GeneralSettingsSection } from "../components/settings/GeneralSettingsSection";
import { NotificationSettingsSection } from "../components/settings/NotificationSettingsSection";

type SettingsTab = "general" | "assignment" | "email" | "notifications";

const TABS: { key: SettingsTab; label: string; icon: typeof SettingsIcon }[] = [
  { key: "general", label: "General", icon: SettingsIcon },
  { key: "assignment", label: "Assignment", icon: Shuffle },
  { key: "email", label: "Email", icon: Mail },
  { key: "notifications", label: "Notifications", icon: Bell },
];

export function SettingsPage() {
  const [tab, setTab] = useState<SettingsTab>("general");

  return (
    <>
      <Header title="Settings" description="Configure how the helpdesk behaves for your team and customers." />

      <div className="flex-1 px-4 py-6 sm:px-6">
        <div className="mb-5 flex flex-wrap gap-2">
          {TABS.map(({ key, label, icon: Icon }) => (
            <button
              key={key}
              type="button"
              onClick={() => setTab(key)}
              className={clsx(
                "flex items-center gap-2 rounded-md px-3 py-1.5 text-sm font-medium transition-colors",
                tab === key
                  ? "bg-brand-purple/15 text-brand-purple ring-1 ring-inset ring-brand-purple/30"
                  : "text-[var(--text-secondary)] hover:bg-[var(--bg-section)] hover:text-[var(--text-primary)]",
              )}
            >
              <Icon className="h-4 w-4" />
              {label}
            </button>
          ))}
        </div>

        {tab === "general" && <GeneralSettingsSection />}
        {tab === "assignment" && <AssignmentModeCard />}
        {tab === "email" && <EmailSettingsSection />}
        {tab === "notifications" && <NotificationSettingsSection />}
      </div>
    </>
  );
}
