import { apiClient } from '../lib/apiClient';
import type { CreateDriverRequest, Driver, PageResponse } from '../lib/types';

export async function listDrivers(page = 0, size = 20): Promise<PageResponse<Driver>> {
  const { data } = await apiClient.get<PageResponse<Driver>>('/drivers', { params: { page, size } });
  return data;
}

export async function createDriver(payload: CreateDriverRequest): Promise<Driver> {
  const { data } = await apiClient.post<Driver>('/drivers', payload);
  return data;
}

export async function archiveDriver(driverId: string): Promise<void> {
  await apiClient.delete(`/drivers/${driverId}`);
}

export async function resetDriverPin(driverId: string, newPin: string): Promise<void> {
  await apiClient.post(`/drivers/${driverId}/reset-pin`, { newPin });
}

export async function revokeDriverSessions(driverId: string): Promise<void> {
  await apiClient.post(`/drivers/${driverId}/revoke-sessions`);
}
