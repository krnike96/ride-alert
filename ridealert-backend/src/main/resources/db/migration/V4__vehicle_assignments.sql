-- RideAlert V4: Vehicle-to-driver assignments and assignment history
-- Enforces one active assigned vehicle per driver and one driver per vehicle.

ALTER TABLE vehicles
    ADD COLUMN assigned_driver_id UUID REFERENCES drivers(id) ON DELETE SET NULL;

CREATE UNIQUE INDEX uq_vehicles_company_assigned_driver
    ON vehicles (company_id, assigned_driver_id)
    WHERE assigned_driver_id IS NOT NULL;

CREATE TABLE vehicle_assignments (
    id            UUID        PRIMARY KEY,
    company_id    UUID        NOT NULL REFERENCES companies(id),
    vehicle_id    UUID        NOT NULL REFERENCES vehicles(id) ON DELETE CASCADE,
    driver_id     UUID        NOT NULL REFERENCES drivers(id) ON DELETE CASCADE,
    assigned_by   UUID        REFERENCES users(id) ON DELETE SET NULL,
    assigned_at   TIMESTAMPTZ NOT NULL,
    unassigned_at TIMESTAMPTZ,
    unassigned_by UUID        REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_vehicle_assignments_time_order
        CHECK (unassigned_at IS NULL OR unassigned_at >= assigned_at)
);

CREATE INDEX idx_vehicle_assignments_vehicle_time
    ON vehicle_assignments (company_id, vehicle_id, assigned_at DESC);

CREATE INDEX idx_vehicle_assignments_driver_time
    ON vehicle_assignments (company_id, driver_id, assigned_at DESC);

CREATE UNIQUE INDEX uq_vehicle_assignments_open_vehicle
    ON vehicle_assignments (company_id, vehicle_id)
    WHERE unassigned_at IS NULL;

CREATE UNIQUE INDEX uq_vehicle_assignments_open_driver
    ON vehicle_assignments (company_id, driver_id)
    WHERE unassigned_at IS NULL;
