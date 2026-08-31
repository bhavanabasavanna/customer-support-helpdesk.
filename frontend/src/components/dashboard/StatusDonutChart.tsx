import type { TicketStatus } from "../../api/types";
import { titleCase } from "../../lib/format";

// Dependency-free inline SVG donut, built entirely from real client-side counts already
// computed on the Dashboard (no chart library, no fabricated data).
const STROKE_COLOR: Record<TicketStatus, string> = {
  OPEN: "var(--accent-cyan)",
  ASSIGNED: "var(--accent-purple)",
  IN_PROGRESS: "var(--accent-amber)",
  WAITING_FOR_CUSTOMER: "var(--accent-amber)",
  RESOLVED: "var(--accent-green)",
  CLOSED: "var(--accent-gray)",
};

const SIZE = 140;
const STROKE_WIDTH = 18;
const RADIUS = (SIZE - STROKE_WIDTH) / 2;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

export function StatusDonutChart({ data }: { data: { status: TicketStatus; count: number }[] }) {
  const total = data.reduce((sum, d) => sum + d.count, 0);

  let cumulative = 0;
  const segments = data
    .filter((d) => d.count > 0)
    .map((d) => {
      const length = total > 0 ? (d.count / total) * CIRCUMFERENCE : 0;
      const offset = cumulative;
      cumulative += length;
      return { ...d, length, offset };
    });

  return (
    <div className="flex flex-wrap items-center gap-4">
      <svg width={SIZE} height={SIZE} viewBox={`0 0 ${SIZE} ${SIZE}`} className="shrink-0 -rotate-90">
        <circle cx={SIZE / 2} cy={SIZE / 2} r={RADIUS} fill="none" stroke="var(--border-card)" strokeWidth={STROKE_WIDTH} />
        {segments.map((seg) => (
          <circle
            key={seg.status}
            cx={SIZE / 2}
            cy={SIZE / 2}
            r={RADIUS}
            fill="none"
            stroke={STROKE_COLOR[seg.status]}
            strokeWidth={STROKE_WIDTH}
            strokeDasharray={`${seg.length} ${CIRCUMFERENCE - seg.length}`}
            strokeDashoffset={-seg.offset}
          />
        ))}
        <text
          x="50%"
          y="50%"
          textAnchor="middle"
          dominantBaseline="middle"
          style={{ fill: "var(--text-primary)", fontSize: 22, fontWeight: 600, transform: "rotate(90deg)", transformOrigin: "center" }}
        >
          {total}
        </text>
      </svg>
      <ul className="flex flex-1 flex-col gap-1 min-w-[140px]">
        {data.map((d) => (
          <li key={d.status} className="flex items-center justify-between gap-3 text-xs">
            <span className="flex items-center gap-2 text-[var(--text-secondary)]">
              <span className="h-2 w-2 rounded-full" style={{ backgroundColor: STROKE_COLOR[d.status] }} />
              {titleCase(d.status)}
            </span>
            <span className="font-medium text-[var(--text-primary)]">{d.count}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
