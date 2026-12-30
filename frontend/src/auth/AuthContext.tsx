import { createContext, useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { LOCAL_USER_KEY, UNAUTHORIZED_EVENT } from '../api/apiClient';

export interface AuthState {
  user: string | null;
  signIn: (user: string) => void;
  signOut: () => void;
}

// eslint-disable-next-line react-refresh/only-export-components
export const AuthContext = createContext<AuthState | null>(null);

/** Placeholder auth provider. Local mode stores the debug user; Cognito arrives in a later task. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<string | null>(() => localStorage.getItem(LOCAL_USER_KEY));

  const signIn = useCallback((u: string) => {
    localStorage.setItem(LOCAL_USER_KEY, u);
    setUser(u);
  }, []);

  const signOut = useCallback(() => {
    localStorage.removeItem(LOCAL_USER_KEY);
    setUser(null);
  }, []);

  useEffect(() => {
    window.addEventListener(UNAUTHORIZED_EVENT, signOut);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, signOut);
  }, [signOut]);

  const value = useMemo(() => ({ user, signIn, signOut }), [user, signIn, signOut]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
