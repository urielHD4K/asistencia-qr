import { LOCAL_USER_KEY } from '../api/apiClient';
import { AuthError, type AuthAdapter } from './adapter';

/** Local mode: the "user" is a debug id sent as X-Debug-User. No password. */
export const localAdapter: AuthAdapter = {
  async currentUser() {
    const u = localStorage.getItem(LOCAL_USER_KEY);
    return u ? { username: u } : null;
  },
  async signIn(username) {
    const u = username.trim();
    if (!u) throw new AuthError('INVALID_CREDENTIALS');
    localStorage.setItem(LOCAL_USER_KEY, u);
    return { username: u };
  },
  async signOut() {
    localStorage.removeItem(LOCAL_USER_KEY);
  },
  async getToken() {
    return localStorage.getItem(LOCAL_USER_KEY);
  },
};
