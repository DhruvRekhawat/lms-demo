import type { FastifyInstance } from "fastify";
import type pg from "pg";
import { type AnswerRecord, type BktParams, type ItemType, replay } from "./bkt.js";
import type { Topic } from "./content.js";

export interface TopicMastery {
  id: string;
  name: { bn: string; en: string };
  /** Mean mastery over the class's students; a student who has not tried the topic counts at p(L0). */
  mastery: number;
  /** Students at or above the mastery threshold. */
  mastered: number;
  /** Students with at least one answer in the topic. */
  practising: number;
  answers: number;
}

export interface QuizSummary {
  quizId: string;
  title: string;
  startedAt: number | null;
  questions: number | null;
  submissions: number;
  meanScore: number | null;
  total: number | null;
}

export interface Dashboard {
  classes: string[];
  classId: string | null;
  students: number;
  answers: number;
  masteryThreshold: number;
  topics: TopicMastery[];
  quizzes: QuizSummary[];
  /** When the last sync batch completed (ISO), or null. */
  lastSyncedAt: string | null;
}

/** Class mastery by topic (replaying the phone's BKT), quiz submissions and the last sync time. */
export async function buildDashboard(pool: pg.Pool, params: BktParams, topics: Topic[], classId?: string): Promise<Dashboard> {
  const classes = (await pool.query("SELECT DISTINCT class_id FROM events WHERE class_id IS NOT NULL ORDER BY class_id")).rows.map(
    (r) => r.class_id as string,
  );
  const cls = classId && classes.includes(classId) ? classId : (classes[0] ?? null);
  const last = (await pool.query("SELECT max(completed_at) AS at FROM sync_batches")).rows[0]?.at as Date | null;

  const empty: Dashboard = {
    classes,
    classId: cls,
    students: 0,
    answers: 0,
    masteryThreshold: params.masteryThreshold,
    topics: topics.map((t) => ({ id: t.id, name: t.name, mastery: params.pInit, mastered: 0, practising: 0, answers: 0 })),
    quizzes: [],
    lastSyncedAt: last ? last.toISOString() : null,
  };
  if (!cls) return empty;

  // Same order the phones apply them: by time, ties by event id.
  const rows = (
    await pool.query(
      "SELECT type, student_id, payload FROM events WHERE class_id = $1 AND type IN ('answer', 'quiz_result', 'quiz_started') ORDER BY occurred_at, event_id",
      [cls],
    )
  ).rows as { type: string; student_id: string | null; payload: Record<string, unknown> }[];

  const answers: AnswerRecord[] = [];
  const students = new Set<string>();
  const answersByTopic = new Map<string, number>();
  const quizzes = new Map<string, QuizSummary & { scores: number[] }>();
  const submitted = new Map<string, Set<string>>();
  const quiz = (id: string, title: string) => {
    let q = quizzes.get(id);
    if (!q) quizzes.set(id, (q = { quizId: id, title, startedAt: null, questions: null, submissions: 0, meanScore: null, total: null, scores: [] }));
    return q;
  };

  for (const r of rows) {
    const p = r.payload;
    if (r.type === "answer" && r.student_id && typeof p.topic === "string") {
      students.add(r.student_id);
      answers.push({
        studentId: r.student_id,
        topic: p.topic,
        itemType: (p.itemType === "numeric" ? "numeric" : "mcq") as ItemType,
        correct: p.correct === true,
        hintsUsed: typeof p.hintsUsed === "number" ? p.hintsUsed : 0,
      });
      answersByTopic.set(p.topic, (answersByTopic.get(p.topic) ?? 0) + 1);
    } else if (r.type === "quiz_started" && typeof p.quizId === "string") {
      const q = quiz(p.quizId, String(p.quizTitle ?? p.quizId));
      q.title = String(p.quizTitle ?? q.title);
      q.startedAt = Number(p.occurredAt);
      q.questions = Array.isArray(p.itemIds) ? p.itemIds.length : null;
    } else if (r.type === "quiz_result" && typeof p.quizId === "string" && r.student_id) {
      students.add(r.student_id);
      const q = quiz(p.quizId, String(p.quizTitle ?? p.quizId));
      // One submission per student per quiz, even if a result arrived twice under new ids.
      let seen = submitted.get(p.quizId);
      if (!seen) submitted.set(p.quizId, (seen = new Set()));
      if (seen.has(r.student_id)) continue;
      seen.add(r.student_id);
      q.submissions += 1;
      q.scores.push(Number(p.score));
      q.total = Number(p.total);
    }
  }

  const mastery = replay(params, answers);
  const n = students.size;
  const topicRows: TopicMastery[] = topics.map((t) => {
    let sum = 0;
    let mastered = 0;
    let practising = 0;
    for (const s of students) {
      const m = mastery.get(s)?.get(t.id);
      if (m !== undefined) practising += 1;
      const v = m ?? params.pInit;
      sum += v;
      if (v >= params.masteryThreshold) mastered += 1;
    }
    return { id: t.id, name: t.name, mastery: n ? sum / n : params.pInit, mastered, practising, answers: answersByTopic.get(t.id) ?? 0 };
  });

  const quizRows = [...quizzes.values()]
    .map(({ scores, ...q }) => {
      const out: QuizSummary = {
        quizId: q.quizId,
        title: q.title,
        startedAt: q.startedAt,
        questions: q.questions,
        submissions: q.submissions,
        meanScore: scores.length ? scores.reduce((a, b) => a + b, 0) / scores.length : null,
        total: q.total ?? q.questions,
      };
      return out;
    })
    .sort((a, b) => (b.startedAt ?? 0) - (a.startedAt ?? 0));

  return { ...empty, students: n, answers: answers.length, topics: topicRows, quizzes: quizRows };
}

export function registerDashboard(app: FastifyInstance, pool: pg.Pool, params: BktParams, topics: Topic[]): void {
  app.get<{ Querystring: { classId?: string } }>("/dashboard", async (req) => buildDashboard(pool, params, topics, req.query.classId));
}
