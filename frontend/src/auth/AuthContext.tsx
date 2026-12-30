import { createContext, useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { setCredentialProvider, UNAUTHORIZED_EVENT } from '../api/apiClient';
import { config } from '../config';
import type { AuthAdapter, AuthUser } from './adapter';
import { localAdapter } from './localAdapter';

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated';

export interface AuthState {
  user: AuthUser | null;
  status: AuthStatus;
  authMode: 'local' | 'cognito';
  adapter: AuthAdapter | null;
  signIn: (username: string, password?: string) => Promise<void>;
  signOut: () => Promise<void>;
  getToken: () => Promise<string | null>;
}

// eslint-disable-next-line react-refresh/only-export-components
export const AuthContext = createContext<AuthState | null>(null);

/** Cognito adapter is imported lazily so Amplify stays out of the entry and /r chunks. */
async function loadDefaultAdapter(): Promise<AuthAdapter> {
  if (config.authMode !== 'cognito') return localAdapter;
  const { createCognitoAdapter } = await import('./cognitoAdapter');
  return createCognitoAdapter(config.cognito);
}

interface Props {
  children: ReactNode;
  /** Injected in tests; defaults to the adapter for the configured mode. */
  adapter?: AuthAdapter;
  authMode?: 'local' | 'cognito';
}

export function AuthProvider({ children, adapter: injected, authMode = config.authMode }: Props) {
  const [adapter, setAdapter] = useState<AuthAdapter | null>(injected ?? null);
  const [user, setUser] = useState<AuthUser | null>(null);
  const [status, setStatus] = useState<AuthStatus>('loading');

  useEffect(() => {
    let active = true;
    (async () => {
      const a = injected ?? (await loadDefaultAdapter());
      const u = await a.currentUser();
      if (!active) return;
      setAdapter(a);
      setUser(u);
      setStatus(u ? 'authenticated' : 'unauthenticated');
    })().catch(() => {
      if (active) setStatus('unauthenticated');
    });
    return () => {
      active = false;
    };
  }, [injected]);

  const signIn = useCallback(
    async (username: string, password = '') => {
      if (!adapter) throw new Error('Auth not ready');
      const u = await adapter.signIn(username, password);
      setUser(u);
      setStatus('authenticated');
    },
    [adapter],
  );

  const signOut = useCallback(async () => {
    try {
      await adapter?.signOut();
    } finally {
      setUser(null);
      setStatus('unauthenticated');
    }
  }, [adapter]);

  const getToken = useCallback(async () => (adapter ? adapter.getToken() : null), [adapter]);

  useEffect(() => {
    setCredentialProvider(getToken);
  }, [getToken]);

  useEffect(() => {
    const handler = () => void signOut();
    window.addEventListener(UNAUTHORIZED_EVENT, handler);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, handler);
  }, [signOut]);

  const value = useMemo<AuthState>(
    () => ({ user, status, authMode, adapter, signIn, signOut, getToken }),
    [user, status, authMode, adapter, signIn, signOut, getToken],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
