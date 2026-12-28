-- RideAlert V2: Performance Indexes for Tenant-Scoped Hot Queries

CREATE INDEX idx_users_company_id ON users (company_id);

CREATE INDEX idx_drivers_company_active ON drivers (company_id, active) WHERE deleted_at IS NULL;

CREATE INDEX idx_vehicles_company_active ON vehicles (company_id, active);

CREATE INDEX idx_devices_company_driver ON devices (company_id, driver_id);

CREATE INDEX idx_trips_company_status_start ON trips (company_id, status, start_timestamp DESC);
CREATE INDEX idx_trips_company_driver_start ON trips (company_id, driver_id, start_timestamp DESC);

CREATE INDEX idx_fatigue_events_company_time ON fatigue_events (company_id, event_timestamp DESC);
CREATE INDEX idx_fatigue_events_trip_time ON fatigue_events (trip_id, event_timestamp ASC);
CREATE INDEX idx_fatigue_events_company_level_time ON fatigue_events (company_id, fatigue_level, event_timestamp DESC);

CREATE INDEX idx_alerts_company_ack_created ON alerts (company_id, acknowledged, created_at DESC);
CREATE INDEX idx_alerts_company_driver_created ON alerts (company_id, driver_id, created_at DESC);

CREATE INDEX idx_sync_logs_company_synced_at ON sync_logs (company_id, synced_at DESC);
