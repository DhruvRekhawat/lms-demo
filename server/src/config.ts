/** Server settings, all from the environment. Nothing secret is kept in the repo. */
export interface Config {
  port: number;
  host: string;
  /** Postgres connection string; when unset the server runs without a database (health reports it). */
  databaseUrl: string | undefined;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  return {
    port: Number(env.PORT ?? 8080),
    host: env.HOST ?? "0.0.0.0",
    databaseUrl: env.DATABASE_URL || undefined,
  };
}
