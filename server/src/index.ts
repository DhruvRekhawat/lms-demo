import pg from "pg";
import { buildApp } from "./app.js";
import { loadConfig } from "./config.js";
import { migrate } from "./db.js";

const config = loadConfig();
const pool = config.databaseUrl ? new pg.Pool({ connectionString: config.databaseUrl, max: 5 }) : undefined;
if (pool) await migrate(pool);
const app = buildApp({ pool, logger: true, syncToken: config.syncToken, contentDir: config.contentDir });
if (pool && !config.syncToken) app.log.warn("SYNC_TOKEN is not set: the teacher phone cannot sync");

for (const signal of ["SIGINT", "SIGTERM"] as const) {
  process.on(signal, () => {
    void app.close().then(() => process.exit(0));
  });
}

await app.listen({ port: config.port, host: config.host });
