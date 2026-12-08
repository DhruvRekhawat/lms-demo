import { join } from "node:path";
import Fastify, { type FastifyInstance } from "fastify";
import pg from "pg";
import { type BktParams, loadParams } from "./bkt.js";
import { loadTopics, type Topic } from "./content.js";
import { registerDashboard } from "./dashboard.js";
import { registerSync } from "./sync.js";

export interface AppOptions {
  /** Postgres pool; omitted in tests and when DATABASE_URL is not set. */
  pool?: pg.Pool;
  logger?: boolean;
  syncToken?: string;
  /** Folder with items.json and bkt_params.json; needed for the sync and dashboard routes. */
  contentDir?: string;
}

export function buildApp(opts: AppOptions = {}): FastifyInstance {
  const app = Fastify({ logger: opts.logger ?? false });
  const { pool } = opts;

  app.get("/health", async (_req, reply) => {
    let db: "ok" | "down" | "not configured" = "not configured";
    if (pool) {
      try {
        await pool.query("select 1");
        db = "ok";
      } catch {
        db = "down";
      }
    }
    // The API itself is healthy even if the database is not: report both, fail only on "down".
    const status = db === "down" ? "degraded" : "ok";
    return reply.code(db === "down" ? 503 : 200).send({ status, db });
  });

  if (pool && opts.contentDir) {
    const params: BktParams = loadParams(join(opts.contentDir, "bkt_params.json"));
    const topics: Topic[] = loadTopics(opts.contentDir);
    registerSync(app, { pool, token: opts.syncToken });
    registerDashboard(app, pool, params, topics);
  }

  if (pool) {
    app.addHook("onClose", async () => {
      await pool.end();
    });
  }
  return app;
}
