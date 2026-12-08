import Fastify, { type FastifyInstance } from "fastify";
import pg from "pg";

export interface AppOptions {
  /** Postgres pool; omitted in tests and when DATABASE_URL is not set. */
  pool?: pg.Pool;
  logger?: boolean;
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

  if (pool) {
    app.addHook("onClose", async () => {
      await pool.end();
    });
  }
  return app;
}
