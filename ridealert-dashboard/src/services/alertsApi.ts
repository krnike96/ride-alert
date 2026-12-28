import { apiClient } from '../lib/apiClient';
import type { AlertItem, PageResponse } from '../lib/types';

export async function listAlerts(params?: {
  acknowledged?: boolean;
  page?: number;
  size?: number;
}): Promise<PageResponse<AlertItem>> {
  const { data } = await apiClient.get<PageResponse<AlertItem>>('/alerts', {
    params: { page: 0, size: 20, ...params },
  });
  return data;
}

export async function acknowledgeAlert(alertId: string, note?: string): Promise<AlertItem> {
  const { data } = await apiClient.patch<AlertItem>(`/alerts/${alertId}/acknowledge`, { note });
  return data;
}
