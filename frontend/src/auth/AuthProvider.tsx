import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { InMemoryWebStorage, UserManager, WebStorageStateStore, type User } from "oidc-client-ts";
import { setAccessToken } from "./token";

const enabled = import.meta.env.VITE_OIDC_ENABLED === "true";
const manager = enabled ? new UserManager({
  authority: import.meta.env.VITE_OIDC_AUTHORITY ?? "http://localhost:8081/realms/deviceflow",
  client_id: import.meta.env.VITE_OIDC_CLIENT_ID ?? "deviceflow-dashboard",
  redirect_uri: import.meta.env.VITE_OIDC_REDIRECT_URI ?? window.location.origin,
  post_logout_redirect_uri: window.location.origin,
  response_type: "code",
  scope: "openid profile email",
  userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() }),
  automaticSilentRenew: false,
}) : null;

type AuthContextValue = {
  enabled: boolean;
  isReady: boolean;
  isAuthenticated: boolean;
  user: User | null;
  login: () => Promise<void>;
  logout: () => Promise<void>;
};
const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [isReady, setIsReady] = useState(!enabled);
  const initializationRef = useRef<Promise<User | null> | null>(null);

  useEffect(() => {
    if (!manager) return;
    let active = true;
    const acceptUser = (next: User | null) => {
      if (!active) return;
      setUser(next);
      setAccessToken(next && !next.expired ? next.access_token : null);
    };
    const loaded = (next: User) => acceptUser(next);
    const unloaded = () => acceptUser(null);
    manager.events.addUserLoaded(loaded);
    manager.events.addUserUnloaded(unloaded);
    manager.events.addAccessTokenExpired(unloaded);

    const callbackPending = new URLSearchParams(window.location.search).has("code")
      || new URLSearchParams(window.location.search).has("error");
    if (!initializationRef.current) {
      initializationRef.current = callbackPending
        ? manager.signinRedirectCallback()
        : manager.getUser();
    }
    void initializationRef.current
      .then((current) => {
        acceptUser(current);
        if (callbackPending) window.history.replaceState({}, document.title, window.location.pathname);
      })
      .catch(() => acceptUser(null))
      .finally(() => {
        if (active) setIsReady(true);
      });

    return () => {
      active = false;
      manager.events.removeUserLoaded(loaded);
      manager.events.removeUserUnloaded(unloaded);
      manager.events.removeAccessTokenExpired(unloaded);
    };
  }, []);

  const login = useCallback(async () => { if (manager) await manager.signinRedirect(); }, []);
  const logout = useCallback(async () => {
    setUser(null);
    setAccessToken(null);
    if (manager) await manager.signoutRedirect();
  }, []);
  const value = useMemo(() => ({
    enabled, isReady, isAuthenticated: !enabled || Boolean(user && !user.expired),
    user, login, logout,
  }), [isReady, user, login, logout]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within AuthProvider");
  return context;
}
