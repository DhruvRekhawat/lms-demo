import { useEffect, useRef, useState } from "react";

/** The shape of GET /dashboard (server/src/dashboard.ts). */
export interface TopicMastery {
  id: string;
  name: { bn: string; en: string };
  mastery: number;
  mastered: number;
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
  lastSyncedAt: string | null;
}

export type Load = { state: "loading" } | { state: "error"; message: string; last?: Dashboard } | { state: "ok"; data: Dashboard };

const POLL_MS = 5_000;

/** Polls the dashboard every few seconds, so a sync from the teacher phone shows up by itself. */
export function useDashboard(classId: string | null): Load {
  const [load, setLoad] = useState<Load>({ state: "loading" });
  const last = useRef<Dashboard | undefined>(undefined);

  useEffect(() => {
    let cancelled = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const tick = async () => {
      try {
        const q = classId ? `?classId=${encodeURIComponent(classId)}` : "";
        const res = await fetch(`/api/dashboard${q}`, { cache: "no-store" });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const data = (await res.json()) as Dashboard;
        last.current = data;
        if (!cancelled) setLoad({ state: "ok", data });
      } catch (e) {
        if (!cancelled) setLoad({ state: "error", message: (e as Error).message, last: last.current });
      } finally {
        if (!cancelled) timer = setTimeout(() => void tick(), POLL_MS);
      }
    };
    void tick();
    return () => {
      cancelled = true;
      if (timer) clearTimeout(timer);
    };
  }, [classId]);

  return load;
}
