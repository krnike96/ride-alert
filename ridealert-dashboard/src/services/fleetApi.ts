import { apiClient } from '../lib/apiClient';
import { getBrowserZoneId } from '../lib/dateUtils';
import type {
  DriverOverview,
  FatigueLevel,
  FleetSummary,
  Incident,
  PageResponse,
  TrendPoint,
} from '../lib/types';

export async function getFleetSummary(date?: string): Promise<FleetSummary> {
  const { data } = await apiClient.get<FleetSummary>('/fleet/summary', {
    params: { date, zoneId: getBrowserZoneId() },
  });
  return data;
}

export async function getFleetIncidents(params: {
  from: string;
  to: string;
  severity?: FatigueLevel;
  page?: number;
  size?: number;
}): Promise<PageResponse<Incident>> {
  const { data } = await apiClient.get<PageResponse<Incident>>('/fleet/incidents', {
    params: { page: 0, size: 50, ...params },
  });
  return data;
}

export async function getDriverOverview(driverId: string, date?: string): Promise<DriverOverview> {
  const { data } = await apiClient.get<DriverOverview>(`/fleet/drivers/${driverId}/overview`, {
    params: { date, zoneId: getBrowserZoneId() },
  });
  return data;
}

export async function getDriverTrend(driverId: string, from: string, to: string): Promise<TrendPoint[]> {
  const { data } = await apiClient.get<TrendPoint[]>(`/fleet/drivers/${driverId}/fatigue-trend`, {
    params: { from, to },
  });
  return data;
}

export async function runRetention(): Promise<{ retentionDays: number; cutoff: string; deletedEvents: number }> {
  const { data } = await apiClient.post('/fleet/retention/run');
  return data;
}
