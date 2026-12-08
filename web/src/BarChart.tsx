import { useId, useState } from "react";

export interface Bar {
  key: string;
  label: string;
  /** Secondary line under the label (counts, notes); text, never colour. */
  detail?: string;
  value: number;
  /** The number at the bar's tip. */
  valueLabel: string;
  /** Rows shown in the tooltip, value first. */
  tooltip: { value: string; label: string }[];
}

interface Props {
  bars: Bar[];
  max: number;
  ticks: { at: number; label: string }[];
  /** Optional reference line, e.g. the mastery threshold. */
  marker?: { at: number; label: string };
  ariaLabel: string;
}

/**
 * Horizontal bars, one series: thin bars from a single baseline with a rounded data end,
 * the value at the tip, hairline gridlines, and a per-bar tooltip on hover and focus.
 * Every value is also in the table view, so the tooltip never gates anything.
 */
export function BarChart({ bars, max, ticks, marker, ariaLabel }: Props) {
  const [hover, setHover] = useState<string | null>(null);
  const id = useId();
  const pct = (v: number) => `${Math.max(0, Math.min(1, v / max)) * 100}%`;

  return (
    <div className="bars" role="list" aria-label={ariaLabel}>
      {marker && (
        <div className="bar-row marker-row" aria-hidden>
          <div className="bar-label" />
          <div className="bar-track">
            <span className="marker-label" style={{ left: pct(marker.at) }}>
              {marker.label}
            </span>
          </div>
        </div>
      )}
      {bars.map((b) => {
        const active = hover === b.key;
        return (
          <div className="bar-row" role="listitem" key={b.key}>
            <div className="bar-label">
              <span className="bar-name">{b.label}</span>
              {b.detail && <span className="bar-detail">{b.detail}</span>}
            </div>
            <div className="bar-track">
              {ticks.map((t) => (
                <span key={t.at} className="grid" style={{ left: pct(t.at) }} aria-hidden />
              ))}
              {marker && <span className="marker" style={{ left: pct(marker.at) }} aria-hidden />}
              <div
                className={`bar-hit${active ? " active" : ""}`}
                tabIndex={0}
                aria-describedby={active ? `${id}-${b.key}` : undefined}
                aria-label={`${b.label}: ${b.valueLabel}`}
                onPointerEnter={() => setHover(b.key)}
                onPointerLeave={() => setHover((h) => (h === b.key ? null : h))}
                onFocus={() => setHover(b.key)}
                onBlur={() => setHover((h) => (h === b.key ? null : h))}
              >
                <div className="bar" style={{ width: pct(b.value) }} />
                <span className="bar-value" style={{ left: pct(b.value) }}>
                  {b.valueLabel}
                </span>
              </div>
              {active && (
                <div className="tooltip" id={`${id}-${b.key}`} role="tooltip" style={{ left: pct(b.value) }}>
                  <div className="tooltip-title">{b.label}</div>
                  {b.tooltip.map((r) => (
                    <div className="tooltip-row" key={r.label}>
                      <strong>{r.value}</strong> <span>{r.label}</span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        );
      })}
      <div className="bar-row axis" aria-hidden>
        <div className="bar-label" />
        <div className="bar-track">
          {ticks.map((t) => (
            <span key={t.at} className="tick" style={{ left: pct(t.at) }}>
              {t.label}
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}
