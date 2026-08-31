import { Globe, Mail } from "lucide-react";
import type { TicketSource } from "../../api/types";
import { SOURCE_STYLES } from "../../lib/badgeStyles";
import { titleCase } from "../../lib/format";

export function SourceBadge({ source }: { source: TicketSource }) {
  const Icon = source === "EMAIL" ? Mail : Globe;
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium whitespace-nowrap ${SOURCE_STYLES[source]}`}
    >
      <Icon className="h-3 w-3" />
      {titleCase(source)}
    </span>
  );
}
