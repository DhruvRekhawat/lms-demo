import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { after, before, describe, test } from "node:test";
import { fileURLToPath } from "node:url";
import { gzipSync } from "node:zlib";
import pg from "pg";
import { buildApp } from "../src/app.js";
import { loadParams, update } from "../src/bkt.js";
import { migrate } from "../src/db.js";
import { CHUNK_SIZE, unpackBatch } from "../src/sync.js";

const contentDir = fileURLToPath(new URL("../../../content/", import.meta.url));
const TOKEN = "test-token-0123456789";
const url = process.env.TEST_DATABASE_URL;

function batch(events: object[]) {
  const gz = gzipSync(Buffer.from(JSON.stringify(events)));
  const chunks: Buffer[] = [];
  for (let i = 0; i < gz.length; i += CHUNK_SIZE) chunks.push(gz.subarray(i, i + CHUNK_SIZE));
  return { id: "batch-" + randomBytes(6).toString("hex"), sha: createHash("sha256").update(gz).digest("hex"), chunks };
}

function answer(i: number, studentId: string, topic: string, correct: boolean, extra: object = {}) {
  return {
    eventId: `ev-${studentId}-${topic}-${i}`, type: "answer", occurredAt: 1_765_000_000_000 + i,
    classId: "IX-A", studentId, itemId: "x", topic, itemType: "mcq", correct, hintsUsed: 0, source: "practice", quizId: null, ...extra,
  };
}

test("unpackBatch rejects a wrong checksum and accepts a good batch", () => {
  const b = batch([{ eventId: "e1", type: "answer", occurredAt: 1 }]);
  assert.throws(() => unpackBatch(b.chunks, "0".repeat(64)), /checksum/);
  assert.equal(unpackBatch(b.chunks, b.sha).length, 1);
});

describe("sync and dashboard against Postgres", { skip: !url }, () => {
  let pool: pg.Pool;
  let app: ReturnType<typeof buildApp>;

  before(async () => {
    pool = new pg.Pool({ connectionString: url });
    await pool.query("DROP TABLE IF EXISTS sync_chunks, sync_batches, events");
    await migrate(pool);
    app = buildApp({ pool, syncToken: TOKEN, contentDir });
  });
  after(async () => {
    await app.close();
  });

  const send = (b: ReturnType<typeof batch>, i: number, token = TOKEN) =>
    app.inject({
      method: "POST",
      url: "/sync",
      headers: {
        authorization: `Bearer ${token}`,
        "content-type": "application/octet-stream",
        "x-batch-id": b.id,
        "x-chunk-index": String(i),
        "x-chunk-count": String(b.chunks.length),
        "x-batch-sha256": b.sha,
      },
      payload: b.chunks[i],
    });

  test("refuses a wrong token, and refuses everything when no token is configured", async () => {
    const b = batch([answer(0, "S-001", "polynomials", true)]);
    assert.equal((await send(b, 0, "wrong-token-000000000")).statusCode, 401);
    const open = buildApp({ pool: new pg.Pool({ connectionString: url }), contentDir });
    const res = await open.inject({ method: "GET", url: "/sync/" + b.id });
    assert.equal(res.statusCode, 503);
    await open.close();
  });

  test("a multi-chunk batch arrives out of order, resumes from its status and stores each event once", async () => {
    // Random noise keeps gzip from shrinking the batch below one chunk.
    const events = Array.from({ length: 600 }, (_, i) => answer(i, "S-NOISE", "number_systems", i % 2 === 0, { noise: randomBytes(180).toString("hex") }));
    const b = batch(events);
    assert.ok(b.chunks.length >= 3, `expected several chunks, got ${b.chunks.length}`);
    const last = b.chunks.length - 1;

    let res = await send(b, last);
    assert.deepEqual(res.json(), { complete: false, received: [last] });
    await send(b, 0);
    await send(b, 0); // a repeat after a lost reply

    // The connection drops; the phone asks what the server holds and sends only the rest.
    const status = (await app.inject({ method: "GET", url: "/sync/" + b.id, headers: { authorization: `Bearer ${TOKEN}` } })).json();
    assert.deepEqual(status.received, [0, last]);
    for (let i = 0; i <= last; i++) {
      if (status.received.includes(i)) continue;
      res = await send(b, i);
    }
    const done = res.json();
    assert.equal(done.complete, true);
    assert.equal(done.accepted, 600);
    assert.equal(done.inserted, 600);

    // Sending the whole batch again changes nothing.
    const again = (await send(b, 0)).json();
    assert.equal(again.complete, true);
    const count = await pool.query("SELECT count(*)::int AS n FROM events WHERE student_id = 'S-NOISE'");
    assert.equal(count.rows[0].n, 600);
    const leftovers = await pool.query("SELECT count(*)::int AS n FROM sync_chunks");
    assert.equal(leftovers.rows[0].n, 0);

    // The same events in a new batch (a retry after a lost final reply) are not stored twice.
    const retry = batch(events.slice(0, 10));
    const r = (await send(retry, 0)).json();
    assert.equal(r.inserted, 0);
  });

  test("a corrupt batch is dropped so the phone can start it again", async () => {
    const b = batch([answer(0, "S-BAD", "polynomials", true)]);
    const bad = { ...b, sha: createHash("sha256").update("something else").digest("hex") };
    const res = await send(bad, 0);
    assert.equal(res.statusCode, 422);
    assert.equal(res.json().restart, true);
    const held = await pool.query("SELECT count(*)::int AS n FROM sync_batches WHERE batch_id = $1", [b.id]);
    assert.equal(held.rows[0].n, 0);
  });

  test("the dashboard replays the phone's BKT for class mastery and counts quiz submissions", async () => {
    await pool.query("DELETE FROM events");
    const quiz = { eventId: "q-start", type: "quiz_started", occurredAt: 1_765_000_000_000, classId: "IX-A", quizId: "Q1", quizTitle: "Class quiz 1", itemIds: ["a", "b", "c", "d", "e"] };
    const events = [
      quiz,
      answer(1, "S-001", "linear_equations", false, { itemType: "numeric" }),
      answer(2, "S-001", "linear_equations", true, { itemType: "numeric", hintsUsed: 1 }),
      answer(3, "S-002", "linear_equations", true),
      { eventId: "r1", type: "quiz_result", occurredAt: 1_765_000_000_100, classId: "IX-A", studentId: "S-001", studentName: "Ananya", quizId: "Q1", quizTitle: "Class quiz 1", score: 4, total: 5 },
      { eventId: "r2", type: "quiz_result", occurredAt: 1_765_000_000_200, classId: "IX-A", studentId: "S-002", studentName: "Rahul", quizId: "Q1", quizTitle: "Class quiz 1", score: 3, total: 5 },
      { eventId: "r2-dup", type: "quiz_result", occurredAt: 1_765_000_000_300, classId: "IX-A", studentId: "S-002", studentName: "Rahul", quizId: "Q1", quizTitle: "Class quiz 1", score: 3, total: 5 },
    ];
    const b = batch(events);
    assert.equal((await send(b, 0)).json().complete, true);

    const d = (await app.inject({ method: "GET", url: "/dashboard?classId=IX-A" })).json();
    const p = loadParams(contentDir + "bkt_params.json");
    const s1 = update(p, update(p, p.pInit, false, "numeric", 0), true, "numeric", 1);
    const s2 = update(p, p.pInit, true, "mcq", 0);
    const le = d.topics.find((t: { id: string }) => t.id === "linear_equations");
    assert.equal(d.classId, "IX-A");
    assert.equal(d.students, 2);
    assert.ok(Math.abs(le.mastery - (s1 + s2) / 2) < 1e-12);
    assert.equal(le.practising, 2);
    const poly = d.topics.find((t: { id: string }) => t.id === "polynomials");
    assert.equal(poly.mastery, p.pInit);
    assert.equal(d.quizzes.length, 1);
    assert.equal(d.quizzes[0].submissions, 2);
    assert.equal(d.quizzes[0].meanScore, 3.5);
    assert.equal(d.quizzes[0].questions, 5);
    assert.ok(d.lastSyncedAt);
  });
});
