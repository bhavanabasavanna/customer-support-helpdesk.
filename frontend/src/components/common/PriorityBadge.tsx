import { AlertTriangle } from "lucide-react";
import { PRIORITY_DOT, PRIORITY_STYLES } from "../../lib/badgeStyles";
import { titleCase } from "../../lib/format";
import type { TicketPriority } from "../../api/types";

export function PriorityBadge({ priority }: { priority: TicketPriority }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium whitespace-nowrap ${PRIORITY_STYLES[priority]}`}
    >
      {priority === "CRITICAL" ? (
        <AlertTriangle className="h-3 w-3" strokeWidth={2.5} />
      ) : (
        <span className={`h-1.5 w-1.5 rounded-full ${PRIORITY_DOT[priority]}`} />
      )}
      {titleCase(priority)}
    </span>
  );
}
