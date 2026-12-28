import { apiClient, setAccessToken } from '../lib/apiClient';
import type { AdminAuthResponse } from '../lib/types';

export interface AdminSignupPayload {
  companyName: string;
  username: string;
  email: string;
  password: string;
  timezone?: string;
}

export interface AdminLoginPayload {
  identifier: string;
  password: string;
}

export async function signupAdmin(payload: AdminSignupPayload): Promise<AdminAuthResponse> {
  const { data } = await apiClient.post<AdminAuthResponse>('/auth/admin/signup', payload);
  setAccessToken(data.accessToken);
  return data;
}

export async function loginAdmin(payload: AdminLoginPayload): Promise<AdminAuthResponse> {
  const { data } = await apiClient.post<AdminAuthResponse>('/auth/admin/login', payload);
  setAccessToken(data.accessToken);
  return data;
}

export async function logoutSession(): Promise<void> {
  try {
    await apiClient.post('/auth/logout', {});
  } finally {
    setAccessToken(null);
  }
}
