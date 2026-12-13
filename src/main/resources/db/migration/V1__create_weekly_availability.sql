-- Based on infra's charts/service-db/files/V1__init.sql. Runs as the owner user availability.

-- Only availability and its Debezium user may connect to this database on the shared server.
REVOKE CONNECT ON DATABASE availability FROM PUBLIC;
GRANT CONNECT ON DATABASE availability TO availability_debezium;

-- Transactional outbox, read by Debezium. No row-level security: Debezium's re-read and the cleanup job
-- would see no rows.
CREATE TABLE outbox (
  id            uuid PRIMARY KEY,
  aggregatetype text NOT NULL,
  aggregateid   text NOT NULL,
  type          text NOT NULL,
  payload       jsonb NOT NULL,
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX outbox_created_at ON outbox (created_at);
GRANT SELECT ON outbox TO availability_debezium;

-- One row per employee who has saved availability; the row is also the lock for concurrent saves.
CREATE TABLE employee_availability (
  org_id      uuid NOT NULL,
  employee_id uuid NOT NULL,
  version     integer NOT NULL CHECK (version >= 0),
  updated_at  timestamptz,
  PRIMARY KEY (org_id, employee_id)
);

-- Recurring weekly slots. Days 1-7 are Monday to Sunday; times are minutes after midnight.
CREATE TABLE weekly_slots (
  org_id       uuid NOT NULL,
  employee_id  uuid NOT NULL,
  day_of_week  smallint NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
  start_minute smallint NOT NULL CHECK (start_minute BETWEEN 0 AND 1439),
  end_minute   smallint NOT NULL CHECK (end_minute BETWEEN 1 AND 1440),
  kind         text NOT NULL CHECK (kind IN ('unavailable', 'prefer_not', 'prefer')),
  CHECK (start_minute < end_minute),
  PRIMARY KEY (org_id, employee_id, day_of_week, start_minute),
  FOREIGN KEY (org_id, employee_id) REFERENCES employee_availability ON DELETE CASCADE
);

ALTER TABLE employee_availability ENABLE ROW LEVEL SECURITY;
ALTER TABLE employee_availability FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant ON employee_availability
  USING (org_id = nullif(current_setting('app.org_id', true), '')::uuid);

ALTER TABLE weekly_slots ENABLE ROW LEVEL SECURITY;
ALTER TABLE weekly_slots FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant ON weekly_slots
  USING (org_id = nullif(current_setting('app.org_id', true), '')::uuid);
