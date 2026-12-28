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

export async function listVehicles(page = 0, size = 20): Promise<PageResponse<VehicleItem>> {
  const { data } = await apiClient.get<PageResponse<VehicleItem>>('/vehicles', {
    params: { page, size },
  });
  return data;
}

export async function createVehicle(payload: CreateVehicleRequest): Promise<VehicleItem> {
  const { data } = await apiClient.post<VehicleItem>('/vehicles', payload);
  return data;
}
