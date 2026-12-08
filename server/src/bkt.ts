import { readFileSync } from "node:fs";

/** The same Bayesian Knowledge Tracing the phone runs, from content/bkt_params.json. */
export interface BktParams {
  pInit: number;
  pTransit: number;
  pSlip: number;
  pGuessMcq: number;
  pGuessNumeric: number;
  pGuessAfterHint: number;
  masteryThreshold: number;
  revisionIntervalsDays: number[];
}

export type ItemType = "mcq" | "numeric";

export function loadParams(path: string): BktParams {
  const raw = JSON.parse(readFileSync(path, "utf8")) as Record<string, unknown>;
  const keys = ["pInit", "pTransit", "pSlip", "pGuessMcq", "pGuessNumeric", "pGuessAfterHint", "masteryThreshold"] as const;
  for (const k of keys) {
    const v = raw[k];
    if (typeof v !== "number" || v < 0 || v > 1) throw new Error(`bkt_params.json: ${k} must be a probability`);
  }
  return raw as unknown as BktParams;
}

/** p(G) for one response, raised for a correct answer after any hint (weaker evidence). */
export function guessFor(p: BktParams, itemType: ItemType, correct: boolean, hintsUsed: number): number {
  const base = itemType === "mcq" ? p.pGuessMcq : p.pGuessNumeric;
  return correct && hintsUsed > 0 ? Math.max(base, p.pGuessAfterHint) : base;
}

/** One BKT step: posterior given the answer, then the chance of learning. */
export function update(p: BktParams, pKnown: number, correct: boolean, itemType: ItemType, hintsUsed: number): number {
  const g = guessFor(p, itemType, correct, hintsUsed);
  const known = correct ? pKnown * (1 - p.pSlip) : pKnown * p.pSlip;
  const unknown = correct ? (1 - pKnown) * g : (1 - pKnown) * (1 - g);
  const total = known + unknown;
  const post = total === 0 ? pKnown : known / total;
  return post + (1 - post) * p.pTransit;
}

export interface AnswerRecord {
  studentId: string;
  topic: string;
  itemType: ItemType;
  correct: boolean;
  hintsUsed: number;
}

/** Replays answers in order and returns mastery by student, then topic. */
export function replay(p: BktParams, answers: Iterable<AnswerRecord>): Map<string, Map<string, number>> {
  const out = new Map<string, Map<string, number>>();
  for (const a of answers) {
    let topics = out.get(a.studentId);
    if (!topics) out.set(a.studentId, (topics = new Map()));
    topics.set(a.topic, update(p, topics.get(a.topic) ?? p.pInit, a.correct, a.itemType, a.hintsUsed));
  }
  return out;
}
