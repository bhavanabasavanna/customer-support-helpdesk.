import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { useNavigate } from "react-router-dom";
import { authApi } from "../api/auth";
import { setSessionExpiredHandler } from "../api/client";
import type { UserSummary } from "../api/types";
import { clearStoredAuth, getStoredAuth, setStoredAuth } from "../lib/authStorage";

interface AuthContextValue {
  user: UserSummary | null;
  login: (email: string, password: string, rememberMe: boolean) => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserSummary | null>(() => getStoredAuth()?.user ?? null);
  const navigate = useNavigate();

  const logout = useCallback(() => {
    clearStoredAuth();
    setUser(null);
    navigate("/login", { replace: true });
  }, [navigate]);

  useEffect(() => {
    setSessionExpiredHandler(logout);
    return () => setSessionExpiredHandler(null);
  }, [logout]);

  // Re-validate a stored session in the background on load (covers a token that expired while
  // the tab was closed, or an account deactivated since) - onSessionExpired above handles the
  // failure case by logging out; a success just refreshes the cached name/role.
  useEffect(() => {
    const stored = getStoredAuth();
    if (!stored) return;
    authApi
      .me()
      .then((freshUser) => {
        setUser(freshUser);
        setStoredAuth({ token: stored.token, user: freshUser });
      })
      .catch(() => {
        // A network error shouldn't log the user out - only a real 401 does, via
        // setSessionExpiredHandler above (client.ts calls it before this promise rejects).
      });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const login = useCallback(async (email: string, password: string, rememberMe: boolean) => {
    const response = await authApi.login({ email, password, rememberMe });
    setStoredAuth({ token: response.token, user: response.user });
    setUser(response.user);
  }, []);

  const value = useMemo(() => ({ user, login, logout }), [user, login, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within an AuthProvider");
  }
  return context;
}
