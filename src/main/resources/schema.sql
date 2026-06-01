CREATE TABLE IF NOT EXISTS arenas (
    name_key TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    owner_uuid TEXT NOT NULL,
    spawn1_world TEXT,
    spawn1_x REAL,
    spawn1_y REAL,
    spawn1_z REAL,
    spawn1_yaw REAL,
    spawn1_pitch REAL,
    spawn2_world TEXT,
    spawn2_x REAL,
    spawn2_y REAL,
    spawn2_z REAL,
    spawn2_yaw REAL,
    spawn2_pitch REAL,
    created_at TIMESTAMP NOT NULL,
    total_duels_hosted INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_arenas_owner_uuid ON arenas(owner_uuid);
