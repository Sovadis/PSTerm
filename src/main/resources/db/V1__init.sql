CREATE TABLE profile (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE,
    theme TEXT NOT NULL,
    font_family TEXT NOT NULL,
    font_size INTEGER NOT NULL,
    background_rgb INTEGER NOT NULL,
    window_width INTEGER NOT NULL,
    window_height INTEGER NOT NULL,
    shell_path TEXT,
    start_dir TEXT,
    is_default INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE syntax_color (
    profile_id INTEGER NOT NULL REFERENCES profile(id) ON DELETE CASCADE,
    token_kind TEXT NOT NULL,
    rgb INTEGER NOT NULL,
    PRIMARY KEY (profile_id, token_kind)
);

CREATE TABLE session_record (
    id TEXT PRIMARY KEY,
    profile_id INTEGER NOT NULL REFERENCES profile(id),
    title TEXT NOT NULL,
    cwd TEXT NOT NULL,
    created_at TEXT NOT NULL,
    closed_at TEXT
);

CREATE TABLE command_history (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id TEXT NOT NULL REFERENCES session_record(id) ON DELETE CASCADE,
    line TEXT NOT NULL,
    exit_code INTEGER,
    started_at TEXT NOT NULL,
    duration_ms INTEGER
);

CREATE TABLE workspace (
    name TEXT PRIMARY KEY,
    layout_json TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE INDEX idx_command_history_session ON command_history(session_id, id);
CREATE INDEX idx_session_record_closed ON session_record(closed_at);

INSERT INTO profile (name, theme, font_family, font_size, background_rgb, window_width, window_height, is_default)
VALUES ('Default', 'light', 'Consolas', 14, 0xFFFFFF, 1100, 700, 1);

INSERT INTO syntax_color (profile_id, token_kind, rgb)
SELECT id, kind, rgb FROM profile,
    (SELECT 'COMMAND' AS kind, 0x0000CC AS rgb
     UNION ALL SELECT 'PARAMETER', 0x6F42C1
     UNION ALL SELECT 'VARIABLE', 0xB15A00
     UNION ALL SELECT 'STRING', 0xA31515
     UNION ALL SELECT 'NUMBER', 0x098658
     UNION ALL SELECT 'COMMENT', 0x6A737D
     UNION ALL SELECT 'OPERATOR', 0x444444
     UNION ALL SELECT 'KEYWORD', 0x0000FF
     UNION ALL SELECT 'TYPE', 0x267F99
     UNION ALL SELECT 'PATH', 0x00796B)
WHERE profile.name = 'Default';
