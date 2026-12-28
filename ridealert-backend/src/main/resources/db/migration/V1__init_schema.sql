-- RideAlert V1: Core Multi-Tenant Relational Schema
-- Strict tenant isolation: company_id is NOT NULL on all tenant-owned tables.
-- All timestamps are stored as TIMESTAMPTZ (UTC).

CREATE TABLE companies (
    id          UUID             PRIMARY KEY,
    name        VARCHAR(255)     NOT NULL,
    timezone    VARCHAR(64)      NOT NULL DEFAULT 'Asia/Kolkata',
    default_lat DOUBLE PRECISION,
    default_lng DOUBLE PRECISION,
    created_at  TIMESTAMPTZ      NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT chk_companies_default_lat CHECK (default_lat IS NULL OR (default_lat BETWEEN -90 AND 90)),
    CONSTRAINT chk_companies_default_lng CHECK (default_lng IS NULL OR (default_lng BETWEEN -180 AND 180))
);

CREATE TABLE users (
    id                    UUID         PRIMARY KEY,
    company_id            UUID         NOT NULL REFERENCES companies(id),
    username              VARCHAR(100) NOT NULL,
    email                 VARCHAR(255) NOT NULL,
    password_hash         VARCHAR(255) NOT NULL,
    role                  VARCHAR(20)  NOT NULL,
    active                BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_login_attempts INT          NOT NULL DEFAULT 0,
    locked_until          TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_username UNIQUE (username),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'OPERATOR')),
    CONSTRAINT chk_users_failed_attempts CHECK (failed_login_attempts >= 0)
);

CREATE TABLE drivers (
    id                   UUID         PRIMARY KEY,
    company_id           UUID         NOT NULL REFERENCES companies(id),
    employee_code        VARCHAR(64)  NOT NULL,
    pin_hash             VARCHAR(255) NOT NULL,
    name                 VARCHAR(255) NOT NULL,
    address              TEXT,
    personal_contact     VARCHAR(32),
    emergency_contact    VARCHAR(32),
    has_licence          BOOLEAN      NOT NULL DEFAULT FALSE,
    default_vehicle_type VARCHAR(20)  NOT NULL DEFAULT 'TWO_WHEELER',
    active               BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_login_attempts INT         NOT NULL DEFAULT 0,
    locked_until         TIMESTAMPTZ,
    deleted_at           TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_drivers_company_employee_code UNIQUE (company_id, employee_code),
    CONSTRAINT chk_drivers_vehicle_type CHECK (default_vehicle_type IN ('TWO_WHEELER', 'TRUCK', 'CAR')),
    CONSTRAINT chk_drivers_failed_attempts CHECK (failed_login_attempts >= 0)
);

CREATE TABLE vehicles (
    id                  UUID        PRIMARY KEY,
    company_id          UUID        NOT NULL REFERENCES companies(id),
    registration_number VARCHAR(50) NOT NULL,
    vehicle_type        VARCHAR(20) NOT NULL,
    active              BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_vehicles_company_registration UNIQUE (company_id, registration_number),
    CONSTRAINT chk_vehicles_vehicle_type CHECK (vehicle_type IN ('TWO_WHEELER', 'TRUCK', 'CAR'))
);

CREATE TABLE devices (
    id                UUID         PRIMARY KEY,
    company_id        UUID         NOT NULL REFERENCES companies(id),
    driver_id         UUID         REFERENCES drivers(id) ON DELETE SET NULL,
    device_identifier VARCHAR(255) NOT NULL,
    app_version       VARCHAR(32),
    last_seen_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_devices_company_identifier UNIQUE (company_id, device_identifier)
);

CREATE TABLE trips (
    id              UUID        PRIMARY KEY,
    company_id      UUID        NOT NULL REFERENCES companies(id),
    driver_id       UUID        NOT NULL REFERENCES drivers(id),
    vehicle_id      UUID        REFERENCES vehicles(id) ON DELETE SET NULL,
    device_id       UUID        REFERENCES devices(id) ON DELETE SET NULL,
    client_trip_id  UUID        NOT NULL,
    start_timestamp TIMESTAMPTZ NOT NULL,
    end_timestamp   TIMESTAMPTZ,
    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_trips_company_client_trip UNIQUE (company_id, client_trip_id),
    CONSTRAINT chk_trips_status CHECK (status IN ('ACTIVE', 'COMPLETED')),
    CONSTRAINT chk_trips_time_order CHECK (end_timestamp IS NULL OR end_timestamp >= start_timestamp)
);

CREATE TABLE fatigue_events (
    id                UUID             PRIMARY KEY,
    company_id        UUID             NOT NULL REFERENCES companies(id),
    trip_id           UUID             NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
    client_event_id   UUID             NOT NULL,
    event_timestamp   TIMESTAMPTZ      NOT NULL,
    fatigue_level     VARCHAR(20)      NOT NULL,
    primary_signal    VARCHAR(20)      NOT NULL,
    eye_closure_score DECIMAL(4, 3),
    drift_score       DECIMAL(4, 3),
    light_condition   VARCHAR(20)      NOT NULL DEFAULT 'NORMAL',
    latitude          DOUBLE PRECISION,
    longitude         DOUBLE PRECISION,
    created_at        TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT uq_fatigue_events_company_client_event UNIQUE (company_id, client_event_id),
    CONSTRAINT chk_fatigue_events_level CHECK (fatigue_level IN ('NORMAL', 'WARNING', 'CRITICAL')),
    CONSTRAINT chk_fatigue_events_signal CHECK (primary_signal IN ('FACIAL', 'MOTION', 'BOTH')),
    CONSTRAINT chk_fatigue_events_light CHECK (light_condition IN ('NORMAL', 'LOW')),
    CONSTRAINT chk_fatigue_events_eye_score CHECK (eye_closure_score IS NULL OR (eye_closure_score BETWEEN 0 AND 1)),
    CONSTRAINT chk_fatigue_events_drift_score CHECK (drift_score IS NULL OR (drift_score BETWEEN 0 AND 1)),
    CONSTRAINT chk_fatigue_events_lat CHECK (latitude IS NULL OR (latitude BETWEEN -90 AND 90)),
    CONSTRAINT chk_fatigue_events_lng CHECK (longitude IS NULL OR (longitude BETWEEN -180 AND 180))
);

CREATE TABLE alerts (
    id               UUID        PRIMARY KEY,
    company_id       UUID        NOT NULL REFERENCES companies(id),
    fatigue_event_id UUID        NOT NULL REFERENCES fatigue_events(id) ON DELETE CASCADE,
    driver_id        UUID        NOT NULL REFERENCES drivers(id),
    severity         VARCHAR(20) NOT NULL,
    acknowledged     BOOLEAN     NOT NULL DEFAULT FALSE,
    acknowledged_by  UUID        REFERENCES users(id) ON DELETE SET NULL,
    acknowledged_at  TIMESTAMPTZ,
    note             TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_alerts_fatigue_event UNIQUE (fatigue_event_id),
    CONSTRAINT chk_alerts_severity CHECK (severity IN ('WARNING', 'CRITICAL'))
);

CREATE TABLE sync_logs (
    id               UUID        PRIMARY KEY,
    company_id       UUID        NOT NULL REFERENCES companies(id),
    device_id        UUID        REFERENCES devices(id) ON DELETE SET NULL,
    trip_id          UUID        REFERENCES trips(id) ON DELETE SET NULL,
    records_received INT         NOT NULL DEFAULT 0,
    records_inserted INT         NOT NULL DEFAULT 0,
    sync_status      VARCHAR(20) NOT NULL,
    synced_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_sync_logs_status CHECK (sync_status IN ('SUCCESS', 'PARTIAL', 'FAILED')),
    CONSTRAINT chk_sync_logs_counts CHECK (records_received >= 0 AND records_inserted >= 0 AND records_inserted <= records_received)
);
