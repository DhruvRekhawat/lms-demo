import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { LANGUAGES } from "./i18n";

type ApiState = "checking" | "ok" | "degraded" | "unreachable";

function useApiHealth(): ApiState {
  const [state, setState] = useState<ApiState>("checking");
  useEffect(() => {
    let cancelled = false;
    fetch("/api/health")
      .then(async (res) => {
        const body = (await res.json()) as { status?: string };
        if (!cancelled) setState(body.status === "ok" ? "ok" : "degraded");
      })
      .catch(() => !cancelled && setState("unreachable"));
    return () => {
      cancelled = true;
    };
  }, []);
  return state;
}

export function App() {
  const { t, i18n } = useTranslation();
  const api = useApiHealth();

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
        <div className="lang" role="group" aria-label={t("language")}>
          {LANGUAGES.map(({ code, label }) => (
            <button
              key={code}
              type="button"
              lang={code}
              aria-pressed={i18n.language === code}
              onClick={() => void i18n.changeLanguage(code)}
            >
              {label}
            </button>
          ))}
        </div>
      </header>
      <main className="main">
        <p className={`api api-${api}`}>
          {t("api.label")}: {t(`api.${api}`)}
        </p>
        <p className="placeholder">{t("comingSoon")}</p>
      </main>
    </>
  );
}
