import assert from "node:assert/strict";
import { test } from "node:test";
import pg from "pg";
import { buildApp } from "../src/app.js";

test("GET /health is ok without a database", async () => {
  const app = buildApp();
  const res = await app.inject({ method: "GET", url: "/health" });
  assert.equal(res.statusCode, 200);
  assert.deepEqual(res.json(), { status: "ok", db: "not configured" });
  await app.close();
});

test("GET /health reports an unreachable database", async () => {
  // Port 9 (discard) refuses connections, so the query fails fast.
  const pool = new pg.Pool({ connectionString: "postgres://x:y@127.0.0.1:9/none", connectionTimeoutMillis: 500 });
  const app = buildApp({ pool });
  const res = await app.inject({ method: "GET", url: "/health" });
  assert.equal(res.statusCode, 503);
  assert.deepEqual(res.json(), { status: "degraded", db: "down" });
  await app.close();
});

test("GET /health checks a real database when TEST_DATABASE_URL is set", { skip: !process.env.TEST_DATABASE_URL }, async () => {
  const pool = new pg.Pool({ connectionString: process.env.TEST_DATABASE_URL });
  const app = buildApp({ pool });
  const res = await app.inject({ method: "GET", url: "/health" });
  assert.equal(res.statusCode, 200);
  assert.deepEqual(res.json(), { status: "ok", db: "ok" });
  await app.close();
});
