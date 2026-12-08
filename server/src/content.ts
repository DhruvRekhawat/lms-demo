import { readFileSync } from "node:fs";
import { join } from "node:path";

export interface Topic {
  id: string;
  name: { bn: string; en: string };
}

/** Topic names for the dashboard, from content/items.json. */
export function loadTopics(contentDir: string): Topic[] {
  const raw = JSON.parse(readFileSync(join(contentDir, "items.json"), "utf8")) as { topics: Topic[] };
  return raw.topics.map((t) => ({ id: t.id, name: { bn: t.name.bn, en: t.name.en } }));
}
