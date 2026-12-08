import { createHash, timingSafeEqual } from "node:crypto";
import { gunzipSync } from "node:zlib";
import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import type pg from "pg";

/**
 * Chunked, resumable upload from the teacher phone.
 *
 * The phone gzips a batch of events (a JSON array), splits the compressed bytes into chunks of
 * at most 32 KB and sends each with:
 *
 *   POST /sync
 *   Authorization: Bearer <sync token>
 *   X-Batch-Id, X-Chunk-Index (0-based), X-Chunk-Count, X-Batch-Sha256 (of the whole gzip)
 *   Content-Type: application/octet-stream
 *
 * Chunks may arrive in any order and more than once. GET /sync/:batchId lists the chunks held,
 * so a phone that lost its connection sends only what is missing. When the last chunk arrives
 * the server checks the checksum, unpacks the batch and stores each event once (by event id).
 */
export const CHUNK_SIZE = 32 * 1024;
const MAX_CHUNKS = 512; // 16 MB of compressed events per batch
const MAX_UNPACKED = 64 * 1024 * 1024;
const BATCH_ID = /^[A-Za-z0-9-]{8,64}$/;
const SHA256 = /^[0-9a-f]{64}$/;

export interface SyncOptions {
  pool: pg.Pool;
  /** Bearer token the phone must send. Without one, sync is refused. */
  token: string | undefined;
}

export interface SyncEvent {
  eventId: string;
  type: string;
  occurredAt: number;
  classId?: string;
  studentId?: string;
  [key: string]: unknown;
}

/** Joins the chunks, checks the checksum and parses the events. Throws on any mismatch. */
export function unpackBatch(chunks: Buffer[], sha256: string): SyncEvent[] {
  const gz = Buffer.concat(chunks);
  const actual = createHash("sha256").update(gz).digest("hex");
  if (actual !== sha256) throw new BatchError("checksum", "batch checksum does not match");
  let text: string;
  try {
    text = gunzipSync(gz, { maxOutputLength: MAX_UNPACKED }).toString("utf8");
  } catch {
    throw new BatchError("gzip", "batch is not valid gzip");
  }
  let data: unknown;
  try {
    data = JSON.parse(text);
  } catch {
    throw new BatchError("json", "batch is not valid JSON");
  }
  if (!Array.isArray(data)) throw new BatchError("json", "batch must be a JSON array of events");
  return data.map((e, i) => validateEvent(e, i));
}

function validateEvent(e: unknown, i: number): SyncEvent {
  const o = e as Record<string, unknown>;
  const ok =
    o !== null &&
    typeof o === "object" &&
    typeof o.eventId === "string" && o.eventId.length > 0 && o.eventId.length <= 100 &&
    typeof o.type === "string" && o.type.length <= 40 &&
    typeof o.occurredAt === "number" && Number.isFinite(o.occurredAt) &&
    (o.classId === undefined || typeof o.classId === "string") &&
    (o.studentId === undefined || typeof o.studentId === "string");
  if (!ok) throw new BatchError("event", `event ${i} is malformed`);
  return o as SyncEvent;
}

export class BatchError extends Error {
  constructor(readonly code: string, message: string) {
    super(message);
  }
}

export function registerSync(app: FastifyInstance, opts: SyncOptions): void {
  const { pool } = opts;
  const expected = opts.token ? Buffer.from(opts.token) : undefined;

  const authorised = (req: FastifyRequest): boolean => {
    if (!expected) return false;
    const header = req.headers.authorization ?? "";
    const given = Buffer.from(header.startsWith("Bearer ") ? header.slice(7) : "");
    return given.length === expected.length && timingSafeEqual(given, expected);
  };

  const deny = (reply: FastifyReply) =>
    expected
      ? reply.code(401).send({ error: "unauthorised" })
      : reply.code(503).send({ error: "sync is not configured on this server (SYNC_TOKEN)" });

  app.addContentTypeParser("application/octet-stream", { parseAs: "buffer", bodyLimit: CHUNK_SIZE }, (_req, body, done) => {
    done(null, body);
  });

  app.get<{ Params: { batchId: string } }>("/sync/:batchId", async (req, reply) => {
    if (!authorised(req)) return deny(reply);
    const { batchId } = req.params;
    if (!BATCH_ID.test(batchId)) return reply.code(400).send({ error: "bad batch id" });
    const batch = await pool.query("SELECT chunk_count, completed_at, event_count FROM sync_batches WHERE batch_id = $1", [batchId]);
    const row = batch.rows[0];
    if (!row) return { exists: false, complete: false, received: [] };
    if (row.completed_at) {
      return { exists: true, complete: true, chunkCount: row.chunk_count, received: range(row.chunk_count), accepted: row.event_count };
    }
    const chunks = await pool.query("SELECT idx FROM sync_chunks WHERE batch_id = $1 ORDER BY idx", [batchId]);
    return { exists: true, complete: false, chunkCount: row.chunk_count, received: chunks.rows.map((r) => r.idx as number) };
  });

  app.post("/sync", async (req, reply) => {
    if (!authorised(req)) return deny(reply);
    const batchId = header(req, "x-batch-id");
    const index = Number(header(req, "x-chunk-index"));
    const count = Number(header(req, "x-chunk-count"));
    const sha256 = header(req, "x-batch-sha256")?.toLowerCase();
    const body = req.body;
    if (!batchId || !BATCH_ID.test(batchId)) return reply.code(400).send({ error: "bad X-Batch-Id" });
    if (!Number.isInteger(count) || count < 1 || count > MAX_CHUNKS) return reply.code(400).send({ error: "bad X-Chunk-Count" });
    if (!Number.isInteger(index) || index < 0 || index >= count) return reply.code(400).send({ error: "bad X-Chunk-Index" });
    if (!sha256 || !SHA256.test(sha256)) return reply.code(400).send({ error: "bad X-Batch-Sha256" });
    if (!Buffer.isBuffer(body) || body.length === 0) return reply.code(400).send({ error: "chunk body must be application/octet-stream" });

    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      await client.query(
        "INSERT INTO sync_batches (batch_id, chunk_count, sha256) VALUES ($1, $2, $3) ON CONFLICT (batch_id) DO NOTHING",
        [batchId, count, sha256],
      );
      // Lock the batch so two last chunks arriving together unpack it only once.
      const batch = (await client.query("SELECT chunk_count, sha256, completed_at, event_count FROM sync_batches WHERE batch_id = $1 FOR UPDATE", [batchId])).rows[0];
      if (batch.chunk_count !== count || batch.sha256 !== sha256) {
        await client.query("ROLLBACK");
        return reply.code(409).send({ error: "batch id reused with different contents" });
      }
      if (batch.completed_at) {
        await client.query("COMMIT");
        return { complete: true, received: range(count), accepted: batch.event_count };
      }
      await client.query("INSERT INTO sync_chunks (batch_id, idx, data) VALUES ($1, $2, $3) ON CONFLICT DO NOTHING", [batchId, index, body]);
      const held = (await client.query("SELECT idx FROM sync_chunks WHERE batch_id = $1 ORDER BY idx", [batchId])).rows.map((r) => r.idx as number);
      if (held.length < count) {
        await client.query("COMMIT");
        return { complete: false, received: held };
      }

      const chunks = (await client.query("SELECT data FROM sync_chunks WHERE batch_id = $1 ORDER BY idx", [batchId])).rows.map((r) => r.data as Buffer);
      let events: SyncEvent[];
      try {
        events = unpackBatch(chunks, sha256);
      } catch (err) {
        // A bad batch cannot be repaired chunk by chunk: drop it so the phone starts it again.
        await client.query("DELETE FROM sync_batches WHERE batch_id = $1", [batchId]);
        await client.query("COMMIT");
        const e = err as BatchError;
        return reply.code(422).send({ error: e.message, code: e.code, restart: true });
      }
      let inserted = 0;
      for (const e of events) {
        const r = await client.query(
          `INSERT INTO events (event_id, type, class_id, student_id, occurred_at, payload, batch_id)
           VALUES ($1, $2, $3, $4, $5, $6, $7) ON CONFLICT (event_id) DO NOTHING`,
          [e.eventId, e.type, e.classId ?? null, e.studentId ?? null, Math.round(e.occurredAt), JSON.stringify(e), batchId],
        );
        inserted += r.rowCount ?? 0;
      }
      await client.query("DELETE FROM sync_chunks WHERE batch_id = $1", [batchId]);
      await client.query("UPDATE sync_batches SET completed_at = now(), event_count = $2 WHERE batch_id = $1", [batchId, events.length]);
      await client.query("COMMIT");
      req.log.info({ batchId, events: events.length, inserted }, "sync batch complete");
      return { complete: true, received: range(count), accepted: events.length, inserted };
    } catch (err) {
      await client.query("ROLLBACK").catch(() => undefined);
      throw err;
    } finally {
      client.release();
    }
  });
}

function header(req: FastifyRequest, name: string): string | undefined {
  const v = req.headers[name];
  return Array.isArray(v) ? v[0] : v;
}

function range(n: number): number[] {
  return Array.from({ length: n }, (_, i) => i);
}
