CREATE TABLE service_health_snapshots (
    service_name VARCHAR(80) PRIMARY KEY,
    health_state VARCHAR(32) NOT NULL,
    observed_at TIMESTAMPTZ NOT NULL
);
