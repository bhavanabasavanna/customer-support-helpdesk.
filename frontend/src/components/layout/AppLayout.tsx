import { useState } from "react";
import { Outlet } from "react-router-dom";
import { MobileNavProvider } from "../../hooks/useMobileNav";
import { Sidebar } from "./Sidebar";

export function AppLayout() {
  const [collapsed, setCollapsed] = useState(false);
  const [isMobileNavOpen, setMobileNavOpen] = useState(false);

  return (
    <div className="relative flex h-screen w-full overflow-hidden bg-[var(--bg-main)]">
      <Sidebar
        collapsed={collapsed}
        onToggle={() => setCollapsed((c) => !c)}
        mobileOpen={isMobileNavOpen}
        onMobileClose={() => setMobileNavOpen(false)}
      />

      <main className="flex min-w-0 flex-1 flex-col overflow-y-auto">
        <MobileNavProvider openMobileNav={() => setMobileNavOpen(true)}>
          <Outlet />
        </MobileNavProvider>
      </main>
    </div>
  );
}
