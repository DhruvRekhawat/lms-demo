import { useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { type Dashboard, useDashboard } from "./api";
import { type Bar, BarChart } from "./BarChart";
import { LANGUAGES } from "./i18n";

type Lang = "bn" | "en";

function useFormat(lang: Lang) {
  return useMemo(() => {
    const locale = lang === "bn" ? "bn-IN" : "en-IN";
    const num = new Intl.NumberFormat(locale, { maximumFractionDigits: 1 });
    const rel = new Intl.RelativeTimeFormat(locale, { numeric: "auto" });
    const date = new Intl.DateTimeFormat(locale, { dateStyle: "medium", timeStyle: "short", hourCycle: "h23" });
    return {
      n: (v: number) => num.format(v),
      pct: (v: number) => `${num.format(Math.round(v * 100))}%`,
      date: (iso: string) => date.format(new Date(iso)),
      ago: (iso: string, now: number) => {
        const s = Math.round((new Date(iso).getTime() - now) / 1000);
        if (Math.abs(s) < 60) return rel.format(s, "second");
        if (Math.abs(s) < 3600) return rel.format(Math.round(s / 60), "minute");
        if (Math.abs(s) < 86400) return rel.format(Math.round(s / 3600), "hour");
        return rel.format(Math.round(s / 86400), "day");
      },
    };
  }, [lang]);
}

/** Re-renders every few seconds so "2 minutes ago" stays true. */
function useNow(ms = 5_000) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    const t = setInterval(() => setNow(Date.now()), ms);
    return () => clearInterval(t);
  }, [ms]);
  return now;
}

export function App() {
  const { t, i18n } = useTranslation();
  const lang: Lang = i18n.language === "bn" ? "bn" : "en";
  const [classId, setClassId] = useState<string | null>(null);
  const load = useDashboard(classId);
  const data = load.state === "ok" ? load.data : load.state === "error" ? load.last : undefined;

  return (
    <>
      <div className="sample-banner" role="note">
        {t("sampleContent")}
      </div>
      <header className="header">
        <div>
          <h1>{t("title")}</h1>
          <p className="subtitle">{t("subtitle")}</p>
        </div>
        <div className="controls">
          {data && data.classes.length > 1 && (
            <label className="class-pick">
              {t("class")}{" "}
              <select value={data.classId ?? ""} onChange={(e) => setClassId(e.target.value)}>
                {data.classes.map((c) => (
                  <option key={c} value={c}>
                    {c}
                  </option>
                ))}
              </select>
            </label>
          )}
          <div className="lang" role="group" aria-label={t("language")}>
            {LANGUAGES.map(({ code, label }) => (
              <button key={code} type="button" lang={code} aria-pressed={lang === code} onClick={() => void i18n.changeLanguage(code)}>
                {label}
              </button>
            ))}
          </div>
        </div>
      </header>
      <main className="main">
        {load.state === "error" && (
          <p className="notice error" role="alert">
            {t("unreachable", { message: load.message })}
          </p>
        )}
        {!data && load.state === "loading" && <p className="muted">{t("loading")}</p>}
        {data && <DashboardView data={data} lang={lang} />}
      </main>
    </>
  );
}

function DashboardView({ data, lang }: { data: Dashboard; lang: Lang }) {
  const { t } = useTranslation();
  const f = useFormat(lang);
  const now = useNow();

  // Briefly mark the page as updated when a new sync lands, for the people watching.
  const [fresh, setFresh] = useState(false);
  const seen = useRef(data.lastSyncedAt);
  useEffect(() => {
    if (data.lastSyncedAt && data.lastSyncedAt !== seen.current) {
      seen.current = data.lastSyncedAt;
      setFresh(true);
      const timer = setTimeout(() => setFresh(false), 6_000);
      return () => clearTimeout(timer);
    }
  }, [data.lastSyncedAt]);

  const masteryBars: Bar[] = data.topics.map((tp) => ({
    key: tp.id,
    label: tp.name[lang],
    detail: t("masteredOf", { mastered: f.n(tp.mastered), students: f.n(data.students) }),
    value: tp.mastery,
    valueLabel: f.pct(tp.mastery),
    tooltip: [
      { value: f.pct(tp.mastery), label: t("classMastery") },
      { value: f.n(tp.mastered), label: t("studentsMastered") },
      { value: f.n(tp.practising), label: t("studentsPractising") },
      { value: f.n(tp.answers), label: t("answersRecorded") },
    ],
  }));

  const quizMax = Math.max(1, data.students, ...data.quizzes.map((q) => q.submissions));
  const quizBars: Bar[] = data.quizzes.map((q) => ({
    key: q.quizId,
    label: q.title,
    detail:
      q.meanScore !== null && q.total
        ? t("meanScore", { score: f.n(q.meanScore), total: f.n(q.total) })
        : t("noSubmissions"),
    value: q.submissions,
    valueLabel: f.n(q.submissions),
    tooltip: [
      { value: f.n(q.submissions), label: t("submissions") },
      ...(q.meanScore !== null && q.total ? [{ value: `${f.n(q.meanScore)} / ${f.n(q.total)}`, label: t("averageScore") }] : []),
      ...(q.startedAt ? [{ value: f.date(new Date(q.startedAt).toISOString()), label: t("started") }] : []),
    ],
  }));

  return (
    <>
      <section className={`sync-line${fresh ? " fresh" : ""}`} aria-live="polite">
        <div>
          <span className="sync-label">{t("lastSynced")}</span>{" "}
          {data.lastSyncedAt ? (
            <>
              <strong>{f.ago(data.lastSyncedAt, now)}</strong>{" "}
              <span className="muted">({f.date(data.lastSyncedAt)})</span>
            </>
          ) : (
            <strong>{t("neverSynced")}</strong>
          )}
          {fresh && <span className="fresh-pill">{t("justUpdated")}</span>}
        </div>
        <div className="stats">
          {data.classId && <span>{t("classLabel", { id: data.classId })}</span>}
          <span>{t("studentsCount", { count: data.students, n: f.n(data.students) })}</span>
          <span>{t("answersCount", { count: data.answers, n: f.n(data.answers) })}</span>
        </div>
      </section>

      <ChartCard
        title={t("masteryTitle")}
        subtitle={t("masterySubtitle", { threshold: f.pct(data.masteryThreshold) })}
        empty={data.students === 0 ? t("noData") : undefined}
        chart={
          <BarChart
            bars={masteryBars}
            max={1}
            ticks={[0, 0.25, 0.5, 0.75, 1].map((v) => ({ at: v, label: f.pct(v) }))}
            marker={{ at: data.masteryThreshold, label: t("masteredLine", { threshold: f.pct(data.masteryThreshold) }) }}
            ariaLabel={t("masteryTitle")}
          />
        }
        table={
          <table>
            <thead>
              <tr>
                <th>{t("topic")}</th>
                <th className="num">{t("classMastery")}</th>
                <th className="num">{t("studentsMastered")}</th>
                <th className="num">{t("studentsPractising")}</th>
                <th className="num">{t("answersRecorded")}</th>
              </tr>
            </thead>
            <tbody>
              {data.topics.map((tp) => (
                <tr key={tp.id}>
                  <td>{tp.name[lang]}</td>
                  <td className="num">{f.pct(tp.mastery)}</td>
                  <td className="num">{f.n(tp.mastered)}</td>
                  <td className="num">{f.n(tp.practising)}</td>
                  <td className="num">{f.n(tp.answers)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        }
      />

      <ChartCard
        title={t("quizTitle")}
        subtitle={t("quizSubtitle")}
        empty={data.quizzes.length === 0 ? t("noQuizzes") : undefined}
        chart={
          <BarChart
            bars={quizBars}
            max={quizMax}
            ticks={niceTicks(quizMax).map((v) => ({ at: v, label: f.n(v) }))}
            ariaLabel={t("quizTitle")}
          />
        }
        table={
          <table>
            <thead>
              <tr>
                <th>{t("quiz")}</th>
                <th>{t("started")}</th>
                <th className="num">{t("submissions")}</th>
                <th className="num">{t("averageScore")}</th>
              </tr>
            </thead>
            <tbody>
              {data.quizzes.map((q) => (
                <tr key={q.quizId}>
                  <td>{q.title}</td>
                  <td>{q.startedAt ? f.date(new Date(q.startedAt).toISOString()) : "—"}</td>
                  <td className="num">{f.n(q.submissions)}</td>
                  <td className="num">{q.meanScore !== null && q.total ? `${f.n(q.meanScore)} / ${f.n(q.total)}` : "—"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        }
      />
      <p className="footnote">{t("footnote")}</p>
    </>
  );
}

function ChartCard({ title, subtitle, chart, table, empty }: { title: string; subtitle: string; chart: React.ReactNode; table: React.ReactNode; empty?: string }) {
  const { t } = useTranslation();
  const [asTable, setAsTable] = useState(false);
  return (
    <section className="card">
      <div className="card-head">
        <div>
          <h2>{title}</h2>
          <p className="muted">{subtitle}</p>
        </div>
        {!empty && (
          <button type="button" className="view-toggle" aria-pressed={asTable} onClick={() => setAsTable((v) => !v)}>
            {asTable ? t("showChart") : t("showTable")}
          </button>
        )}
      </div>
      {empty ? <p className="muted empty">{empty}</p> : asTable ? table : chart}
    </section>
  );
}

/** Whole-number ticks from 0 to max, about four steps. */
function niceTicks(max: number): number[] {
  const step = Math.max(1, Math.ceil(max / 4));
  const out: number[] = [];
  for (let v = 0; v <= max; v += step) out.push(v);
  if (out[out.length - 1] !== max) out.push(max);
  return out;
}
