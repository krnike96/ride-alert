export type Role = 'ADMIN' | 'OPERATOR' | 'DRIVER';
export type VehicleType = 'TWO_WHEELER' | 'TRUCK' | 'CAR';
export type FatigueLevel = 'NORMAL' | 'WARNING' | 'CRITICAL';
export type PrimarySignal = 'FACIAL' | 'MOTION' | 'BOTH';
export type LightCondition = 'NORMAL' | 'LOW';
export type AlertSeverity = 'WARNING' | 'CRITICAL';
export type TripStatus = 'ACTIVE' | 'COMPLETED';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface UserSummary {
  id: string;
  companyId: string;
  username: string;
  email: string;
  role: Role;
}

export interface AdminAuthResponse {
  accessToken: string;
  expiresInSeconds: number;
  user: UserSummary;
}

export interface TokenRefreshResponse {
  accessToken: string;
  refreshToken: string | null;
  expiresInSeconds: number;
}

export interface Driver {
  id: string;
  employeeCode: string;
  name: string;
  address: string | null;
  personalContact: string | null;
  emergencyContact: string | null;
  hasLicence: boolean;
  defaultVehicleType: VehicleType;
  active: boolean;
  assignedVehicleId?: string | null;
  assignedVehicleRegistrationNumber?: string | null;
  assignedVehicleType?: VehicleType | null;
}

export interface CreateDriverRequest {
  employeeCode: string;
  initialPin: string;
  name: string;
  address?: string;
  personalContact?: string;
  emergencyContact?: string;
  hasLicence: boolean;
  defaultVehicleType?: VehicleType;
}

export interface FleetSummary {
  date: string;
  zoneId: string;
  activeDrivers: number;
  fatigueFlags: number;
  criticalEvents: number;
  unacknowledgedAlerts: number;
}

export interface Incident {
  id: string;
  tripId: string;
  driverId: string | null;
  driverName: string;
  employeeCode: string | null;
  vehicleId: string | null;
  vehicleRegistrationNumber: string | null;
  eventTimestamp: string;
  fatigueLevel: FatigueLevel;
  primarySignal: PrimarySignal;
  lightCondition: LightCondition;
  latitude: number | null;
  longitude: number | null;
}

export interface DriverOverview {
  driver: Driver;
  date: string;
  zoneId: string;
  status: 'ACTIVE' | 'INACTIVE';
  totalTrips: number;
  fatigueFlags: number;
  criticalEvents: number;
  incidents: Incident[];
}

export interface AlertItem {
  id: string;
  fatigueEventId: string;
  driverId: string;
  driverName: string;
  employeeCode: string | null;
  vehicleId: string | null;
  vehicleRegistrationNumber: string | null;
  severity: AlertSeverity;
  acknowledged: boolean;
  acknowledgedBy: string | null;
  acknowledgedAt: string | null;
  note: string | null;
  createdAt: string;
}

export interface TripItem {
  id: string;
  clientTripId: string;
  driverId: string;
  vehicleId: string | null;
  deviceId: string | null;
  status: TripStatus;
  startTimestamp: string;
  endTimestamp: string | null;
}

export interface ApiFieldError {
  field: string;
  message: string;
}

export interface ProblemDetailError {
  status: number;
  code: string;
  title: string;
  detail: string;
  traceId?: string;
  errors?: ApiFieldError[];
}
