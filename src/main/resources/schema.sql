CREATE TABLE IF NOT EXISTS appliances (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    type TEXT NOT NULL,
    manufacturer TEXT,
    model TEXT,
    network_address TEXT
);

CREATE TABLE IF NOT EXISTS appliance_sensors (
    appliance_id TEXT NOT NULL REFERENCES appliances(id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    sensor TEXT NOT NULL,
    PRIMARY KEY (appliance_id, position)
);

CREATE TABLE IF NOT EXISTS appliance_capabilities (
    appliance_id TEXT NOT NULL REFERENCES appliances(id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    capability TEXT NOT NULL,
    PRIMARY KEY (appliance_id, position)
);

CREATE TABLE IF NOT EXISTS latest_readings (
    appliance_id TEXT PRIMARY KEY REFERENCES appliances(id) ON DELETE CASCADE,
    timestamp TEXT NOT NULL,
    temperature REAL,
    power_usage REAL,
    operating_state TEXT,
    ingested_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS telemetry_readings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    appliance_id TEXT NOT NULL REFERENCES appliances(id) ON DELETE CASCADE,
    timestamp TEXT NOT NULL,
    temperature REAL,
    power_usage REAL,
    operating_state TEXT,
    ingested_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_telemetry_appliance
    ON telemetry_readings(appliance_id, id);

CREATE INDEX IF NOT EXISTS idx_telemetry_ingested
    ON telemetry_readings(ingested_at);

CREATE TABLE IF NOT EXISTS usage_sessions (
    id TEXT PRIMARY KEY,
    appliance_id TEXT NOT NULL REFERENCES appliances(id) ON DELETE CASCADE,
    started_at TEXT NOT NULL,
    ended_at TEXT,
    reading_count INTEGER NOT NULL DEFAULT 0,
    temperature_count INTEGER NOT NULL DEFAULT 0,
    current_temperature REAL,
    minimum_temperature REAL,
    maximum_temperature REAL,
    temperature_sum REAL NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_sessions_appliance
    ON usage_sessions(appliance_id, started_at);

CREATE TABLE IF NOT EXISTS tasks (
    id TEXT PRIMARY KEY,
    queue_sequence INTEGER NOT NULL UNIQUE,
    appliance_id TEXT NOT NULL REFERENCES appliances(id) ON DELETE CASCADE,
    type TEXT NOT NULL,
    duration_minutes INTEGER,
    level INTEGER,
    target_temperature REAL,
    program TEXT,
    delay_minutes INTEGER,
    status TEXT NOT NULL,
    created_at TEXT NOT NULL,
    started_at TEXT,
    completed_at TEXT,
    error_message TEXT
);

CREATE INDEX IF NOT EXISTS idx_tasks_appliance
    ON tasks(appliance_id, queue_sequence);
