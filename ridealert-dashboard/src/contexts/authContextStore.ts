import { createContext, useContext } from 'react';
import type { Role } from '../lib/types';

export interface SessionInfo {
  userId: string;
  companyId: string;
  role: Role;
  handle: string;
}

export interface AuthContextValue {
  session: SessionInfo | null;
  accessToken: string | null;
  initializing: boolean;
  login: (payload: { identifier: string; password: string }) => Promise<void>;
  signup: (payload: {
    companyName: string;
    username: string;
    email: string;
    password: string;
    timezone?: string;
  }) => Promise<void>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
