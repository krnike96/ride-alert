import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import type { ProblemDetailError, TokenRefreshResponse } from './types';

export const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/api/v1';

let inMemoryAccessToken: string | null = null;
let refreshPromise: Promise<string | null> | null = null;
let onUnauthorizedCallback: (() => void) | null = null;

export function setAccessToken(token: string | null): void {
  inMemoryAccessToken = token;
}

export function getAccessToken(): string | null {
  return inMemoryAccessToken;
}

export function registerUnauthorizedHandler(handler: (() => void) | null): void {
  onUnauthorizedCallback = handler;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly traceId?: string;
  readonly fieldErrors: Array<{ field: string; message: string }>;

  constructor(problem: ProblemDetailError) {
    super(problem.detail || problem.title || 'Request failed');
    this.name = 'ApiError';
    this.status = problem.status;
    this.code = problem.code;
    this.traceId = problem.traceId;
    this.fieldErrors = problem.errors ?? [];
  }
}

export function parseApiError(err: unknown): ApiError {
  if (err instanceof ApiError) {
    return err;
  }
  if (axios.isAxiosError(err)) {
    const axiosErr = err as AxiosError<Partial<ProblemDetailError>>;
    const data = axiosErr.response?.data;
    const status = axiosErr.response?.status ?? 0;
    return new ApiError({
      status,
      code: data?.code ?? (status === 0 ? 'NETWORK_ERROR' : 'REQUEST_ERROR'),
      title: data?.title ?? 'Request Error',
      detail: data?.detail ?? (status === 0 ? 'Unable to reach backend server.' : axiosErr.message),
      traceId: data?.traceId,
      errors: data?.errors,
    });
  }
  return new ApiError({
    status: 0,
    code: 'UNKNOWN_ERROR',
    title: 'Error',
    detail: err instanceof Error ? err.message : 'An unexpected error occurred.',
  });
}

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
});

export async function refreshAccessToken(): Promise<string | null> {
  if (!refreshPromise) {
    refreshPromise = axios
      .post<TokenRefreshResponse>(`${API_BASE_URL}/auth/refresh`, {}, { withCredentials: true })
      .then((res) => {
        setAccessToken(res.data.accessToken);
        return res.data.accessToken;
      })
      .catch(() => {
        setAccessToken(null);
        return null;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

apiClient.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  if (inMemoryAccessToken && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${inMemoryAccessToken}`;
  }
  return config;
});

interface RetriableConfig extends InternalAxiosRequestConfig {
  _retried?: boolean;
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetriableConfig | undefined;
    const isAuthCall = original?.url?.startsWith('/auth/');

    if (error.response?.status === 401 && original && !original._retried && !isAuthCall) {
      original._retried = true;
      const newToken = await refreshAccessToken();
      if (newToken) {
        original.headers.Authorization = `Bearer ${newToken}`;
        return apiClient(original);
      }
      onUnauthorizedCallback?.();
    }
    return Promise.reject(parseApiError(error));
  }
);
