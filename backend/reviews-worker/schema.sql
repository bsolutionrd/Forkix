CREATE TABLE IF NOT EXISTS reviews (
  id TEXT PRIMARY KEY,
  app_id TEXT NOT NULL,
  device_id TEXT NOT NULL,
  stars INTEGER NOT NULL CHECK (stars BETWEEN 1 AND 5),
  comment TEXT NOT NULL DEFAULT '',
  created_at INTEGER NOT NULL,
  UNIQUE (app_id, device_id)
);

CREATE INDEX IF NOT EXISTS idx_reviews_app_id ON reviews (app_id);

CREATE TABLE IF NOT EXISTS rate_limits (
  device_id TEXT NOT NULL,
  window_start INTEGER NOT NULL,
  hits INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (device_id, window_start)
);
