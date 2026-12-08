import { fileURLToPath } from "node:url";

/** Server settings, all from the environment. Nothing secret is kept in the repo. */
export interface Config {
  port: number;
  host: string;
  /** Postgres connection string; when unset the server runs without a database (health reports it). */
  databaseUrl: string | undefined;
  /** Bearer token the teacher phone sends with each sync chunk. Sync is refused without one. */
  syncToken: string | undefined;
  /** Folder holding items.json and bkt_params.json (shared with the app). */
  contentDir: string;
}

// dist/src/config.js → repo/content
const defaultContentDir = fileURLToPath(new URL("../../../content/", import.meta.url));

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  return {
    port: Number(env.PORT ?? 8080),
    host: env.HOST ?? "0.0.0.0",
    databaseUrl: env.DATABASE_URL || undefined,
    syncToken: env.SYNC_TOKEN || undefined,
    contentDir: env.CONTENT_DIR || defaultContentDir,
  };
}
