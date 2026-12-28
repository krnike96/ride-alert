import { apiClient } from '../lib/apiClient';
import type { PageResponse, TripItem } from '../lib/types';

export async function listTrips(params?: {
  driverId?: string;
  page?: number;
  size?: number;
}): Promise<PageResponse<TripItem>> {
  const { data } = await apiClient.get<PageResponse<TripItem>>('/trips', {
    params: { page: 0, size: 20, ...params },
  });
  return data;
}
