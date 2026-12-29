import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  refreshAccessToken,
  registerTokenUpdateHandler,
  registerUnauthorizedHandler,
  setAccessToken,
} from '../lib/apiClient';
import {
  loginAdmin,
  logoutSession,
  signupAdmin,
  type AdminLoginPayload,
  type AdminSignupPayload,
} from '../services/authApi';
import type { Role } from '../lib/types';
import { AuthContext, type SessionInfo } from './authContextStore';

function decodeSessionFromJwt(token: string): SessionInfo | null {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, '=');
    const binary = atob(padded);
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
    const json = new TextDecoder().decode(bytes);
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

  const clearAuthState = useCallback(() => {
    setTokenState(null);
    setSession(null);
  }, []);

  const clearAuth = useCallback(() => {
    setAccessToken(null, true);
    clearAuthState();
  }, [clearAuthState]);

  const applyToken = useCallback((token: string) => {
    const parsed = decodeSessionFromJwt(token);
    if (!parsed) {
      setAccessToken(null, true);
      clearAuthState();
      return;
    }
    setAccessToken(token);
    setTokenState(token);
    setSession(parsed);
  }, [clearAuthState]);

  useEffect(() => {
    registerUnauthorizedHandler(clearAuth);
    registerTokenUpdateHandler((nextToken) => {
      if (!nextToken) {
        clearAuthState();
        return;
      }
      const parsed = decodeSessionFromJwt(nextToken);
      if (!parsed) {
        clearAuthState();
        return;
      }
      setTokenState(nextToken);
      setSession(parsed);
    });
    return () => {
      registerUnauthorizedHandler(null);
      registerTokenUpdateHandler(null);
    };
  }, [clearAuth, clearAuthState]);

  useEffect(() => {
    try {
      localStorage.removeItem('adminToken');
    } catch {
      // Ignore storage access errors in restricted browsing contexts.
    }

    let cancelled = false;
    refreshAccessToken()
      .then((token) => {
        if (cancelled) return;
        if (token) applyToken(token);
        else clearAuthState();
      })
      .finally(() => {
        if (!cancelled) setInitializing(false);
      });

    return () => {
      cancelled = true;
    };
  }, [applyToken, clearAuthState]);

  const login = useCallback(async (payload: AdminLoginPayload) => {
    const res = await loginAdmin(payload);
    applyToken(res.accessToken);
  }, [applyToken]);

  const signup = useCallback(async (payload: AdminSignupPayload) => {
    const res = await signupAdmin(payload);
    applyToken(res.accessToken);
  }, [applyToken]);

  const logout = useCallback(async () => {
    try {
      await logoutSession();
    } finally {
      clearAuth();
    }
  }, [clearAuth]);

  const value = useMemo(
    () => ({ session, accessToken, initializing, login, signup, logout }),
    [session, accessToken, initializing, login, signup, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
