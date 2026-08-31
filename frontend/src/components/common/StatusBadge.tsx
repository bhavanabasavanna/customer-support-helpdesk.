import { STATUS_DOT, STATUS_STYLES } from "../../lib/badgeStyles";
import { titleCase } from "../../lib/format";
import type { TicketStatus } from "../../api/types";

export function StatusBadge({ status }: { status: TicketStatus }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium whitespace-nowrap ${STATUS_STYLES[status]}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${STATUS_DOT[status]}`} />
      {titleCase(status)}
    </span>
  );
}
