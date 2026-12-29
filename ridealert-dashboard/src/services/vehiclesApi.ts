import { apiClient } from '../lib/apiClient';
import type { PageResponse, VehicleType } from '../lib/types';

export interface VehicleItem {
  id: string;
  registrationNumber: string;
  vehicleType: VehicleType;
  active: boolean;
  assignedDriverId: string | null;
  assignedDriverName: string | null;
  assignedDriverCode: string | null;
}

export interface VehicleAssignmentItem {
  id: string;
  vehicleId: string;
  driverId: string;
  driverName: string;
  driverEmployeeCode: string | null;
  assignedBy: string | null;
  assignedByUsername: string | null;
  assignedAt: string;
  unassignedBy: string | null;
  unassignedByUsername: string | null;
  unassignedAt: string | null;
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

export async function assignVehicle(id: string, driverId: string): Promise<VehicleItem> {
  const { data } = await apiClient.put<VehicleItem>(
    `/vehicles/${encodeURIComponent(id)}/assignment`,
    { driverId }
  );
  return data;
}

export async function unassignVehicle(id: string): Promise<VehicleItem> {
  const { data } = await apiClient.delete<VehicleItem>(
    `/vehicles/${encodeURIComponent(id)}/assignment`
  );
  return data;
}

export async function listVehicleAssignments(
  id: string,
  page = 0,
  size = 20
): Promise<PageResponse<VehicleAssignmentItem>> {
  const { data } = await apiClient.get<PageResponse<VehicleAssignmentItem>>(
    `/vehicles/${encodeURIComponent(id)}/assignments`,
    { params: { page, size } }
  );
  return data;
}
