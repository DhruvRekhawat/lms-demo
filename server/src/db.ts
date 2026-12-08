import type pg from "pg";

/** Creates the tables if they do not exist. Safe to run on every start. */
export async function migrate(pool: pg.Pool): Promise<void> {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS events (
      event_id    text PRIMARY KEY,
      type        text NOT NULL,
      class_id    text,
      student_id  text,
      occurred_at bigint NOT NULL,
      payload     jsonb NOT NULL,
      batch_id    text,
      received_at timestamptz NOT NULL DEFAULT now()
    );
    CREATE INDEX IF NOT EXISTS events_class_type ON events (class_id, type, occurred_at);

    CREATE TABLE IF NOT EXISTS sync_batches (
      batch_id     text PRIMARY KEY,
      chunk_count  integer NOT NULL,
      sha256       text NOT NULL,
      created_at   timestamptz NOT NULL DEFAULT now(),
      completed_at timestamptz,
      event_count  integer
    );

    CREATE TABLE IF NOT EXISTS sync_chunks (
      batch_id text NOT NULL REFERENCES sync_batches (batch_id) ON DELETE CASCADE,
      idx      integer NOT NULL,
      data     bytea NOT NULL,
      PRIMARY KEY (batch_id, idx)
    );
  `);
}
