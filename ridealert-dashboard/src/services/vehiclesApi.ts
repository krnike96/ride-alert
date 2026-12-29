import { apiClient } from '../lib/apiClient';
import type { PageResponse, VehicleType } from '../lib/types';

export interface VehicleItem {
  id: string;
  registrationNumber: string;
  vehicleType: VehicleType;
  active: boolean;
}

export interface CreateVehicleRequest {
  registrationNumber: string;
  vehicleType: VehicleType;
}

export interface UpdateVehicleRequest {
  registrationNumber?: string;
  vehicleType?: VehicleType;
  active?: boolean;
}

export async function listVehicles(
  page = 0,
  size = 20,
  includeInactive = false
): Promise<PageResponse<VehicleItem>> {
  const { data } = await apiClient.get<PageResponse<VehicleItem>>('/vehicles', {
    params: { page, size, includeInactive },
  });
  return data;
}

export async function createVehicle(payload: CreateVehicleRequest): Promise<VehicleItem> {
  const { data } = await apiClient.post<VehicleItem>('/vehicles', payload);
  return data;
}

export async function updateVehicle(
  id: string,
  payload: UpdateVehicleRequest
): Promise<VehicleItem> {
  const { data } = await apiClient.patch<VehicleItem>(`/vehicles/${encodeURIComponent(id)}`, payload);
  return data;
}

export async function deactivateVehicle(id: string): Promise<void> {
  await apiClient.delete(`/vehicles/${encodeURIComponent(id)}`);
}
