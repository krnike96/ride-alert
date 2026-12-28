import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  refreshAccessToken,
  registerUnauthorizedHandler,
  setAccessToken,
} from '../lib/apiClient';
import { loginAdmin, logoutSession, signupAdmin, type AdminLoginPayload, type AdminSignupPayload } from '../services/authApi';
import type { Role } from '../lib/types';

export interface SessionInfo {
  userId: string;
  companyId: string;
  role: Role;
  handle: string;
}

interface AuthContextValue {
  session: SessionInfo | null;
  accessToken: string | null;
  initializing: boolean;
  login: (payload: AdminLoginPayload) => Promise<void>;
  signup: (payload: AdminSignupPayload) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function decodeSessionFromJwt(token: string): SessionInfo | null {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const json = atob(base64);
    const payload = JSON.parse(json) as {
      sub?: string;
      company_id?: string;
      role?: Role;
      handle?: string;
    };
    if (!payload.sub || !payload.company_id || !payload.role) return null;
    return {
      userId: payload.sub,
      companyId: payload.company_id,
      role: payload.role,
      handle: payload.handle ?? '',
    };
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [accessToken, setTokenState] = useState<string | null>(null);
  const [session, setSession] = useState<SessionInfo | null>(null);
  const [initializing, setInitializing] = useState(true);

  const clearAuth = useCallback(() => {
    setAccessToken(null);
    setTokenState(null);
    setSession(null);
  }, []);

  const applyToken = useCallback((token: string) => {
    setAccessToken(token);
    setTokenState(token);
    setSession(decodeSessionFromJwt(token));
  }, []);

  useEffect(() => {
    registerUnauthorizedHandler(clearAuth);
    return () => registerUnauthorizedHandler(null);
  }, [clearAuth]);

  useEffect(() => {
    // Clear legacy localStorage key from old Node.js backend
    localStorage.removeItem('adminToken');

    let cancelled = false;
    refreshAccessToken()
      .then((token) => {
        if (cancelled) return;
        if (token) applyToken(token);
        else clearAuth();
      })
      .finally(() => {
        if (!cancelled) setInitializing(false);
      });

    return () => {
      cancelled = true;
    };
  }, [applyToken, clearAuth]);

  const login = useCallback(async (payload: AdminLoginPayload) => {
    const res = await loginAdmin(payload);
    applyToken(res.accessToken);
  }, [applyToken]);

  const signup = useCallback(async (payload: AdminSignupPayload) => {
    const res = await signupAdmin(payload);
    applyToken(res.accessToken);
  }, [applyToken]);

  const logout = useCallback(async () => {
    await logoutSession();
    clearAuth();
  }, [clearAuth]);

  const value = useMemo(
    () => ({ session, accessToken, initializing, login, signup, logout }),
    [session, accessToken, initializing, login, signup, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
