import { createContext, useContext, type ReactNode } from "react";

interface MobileNavContextValue {
  openMobileNav: () => void;
}

const MobileNavContext = createContext<MobileNavContextValue | null>(null);

export function MobileNavProvider({
  openMobileNav,
  children,
}: {
  openMobileNav: () => void;
  children: ReactNode;
}) {
  return <MobileNavContext.Provider value={{ openMobileNav }}>{children}</MobileNavContext.Provider>;
}

// Header lives inside every page and needs to open the sidebar drawer on small screens; the
// open/closed state itself lives in AppLayout (Sidebar needs it too, for the drawer transform).
// A context avoids threading this callback through every page's <Header /> call site.
export function useMobileNav() {
  const ctx = useContext(MobileNavContext);
  if (!ctx) {
    throw new Error("useMobileNav must be used within AppLayout");
  }
  return ctx;
}
