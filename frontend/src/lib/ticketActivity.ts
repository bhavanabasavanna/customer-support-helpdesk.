import { Flag, History, Mail, Paperclip, PlusCircle, RefreshCw, UserCog, Users } from "lucide-react";
import type { LucideIcon } from "lucide-react";
import type { TicketHistoryEntry, TicketSource } from "../api/types";
import { titleCase } from "./format";

/**
 * Turns one raw TicketHistory row into a human-readable activity line + icon. Extracted from the
 * old standalone TicketTimeline component so both the ticket detail page's merged
 * conversation/activity feed and any future consumer share exactly one mapping - the backend's
 * `fieldChanged` values (see TicketService.recordHistory call sites) are the source of truth this
 * must stay in sync with.
 */
export function describeActivity(
  entry: TicketHistoryEntry,
  userNameById: Map<number, string>,
  ticketSource: TicketSource | undefined,
): { text: string; icon: LucideIcon } {
  if (entry.fieldChanged === "status" && entry.oldValue === null) {
    const createdText =
      ticketSource === "EMAIL"
        ? `Ticket created automatically from email (${titleCase(entry.newValue ?? "")})`
        : `Ticket created (${titleCase(entry.newValue ?? "")})`;
    return { text: createdText, icon: PlusCircle };
  }

  if (entry.fieldChanged === "status") {
    return {
      text: `Status changed ${titleCase(entry.oldValue ?? "")} → ${titleCase(entry.newValue ?? "")}`,
      icon: RefreshCw,
    };
  }

  if (entry.fieldChanged === "priority") {
    return {
      text: `Priority changed ${titleCase(entry.oldValue ?? "")} → ${titleCase(entry.newValue ?? "")}`,
      icon: Flag,
    };
  }

  if (entry.fieldChanged === "assignedAgent") {
    const newName = entry.newValue ? (userNameById.get(Number(entry.newValue)) ?? `User #${entry.newValue}`) : null;
    const oldName = entry.oldValue ? (userNameById.get(Number(entry.oldValue)) ?? `User #${entry.oldValue}`) : null;
    if (!oldName && newName) return { text: `Assigned to ${newName}`, icon: UserCog };
    if (oldName && newName) return { text: `Reassigned from ${oldName} to ${newName}`, icon: UserCog };
    if (oldName && !newName) return { text: `Unassigned from ${oldName}`, icon: UserCog };
    return { text: "Assignment changed", icon: UserCog };
  }

  if (entry.fieldChanged === "autoAssignedAgent") {
    const newName = entry.newValue ? (userNameById.get(Number(entry.newValue)) ?? `User #${entry.newValue}`) : "an agent";
    return { text: `Automatically assigned to ${newName}`, icon: UserCog };
  }

  if (entry.fieldChanged === "comment") {
    return {
      text: entry.newValue === "internal note" ? "Internal note added" : "Public reply sent to customer",
      icon: History,
    };
  }

  if (entry.fieldChanged === "customerReply") {
    return { text: "Customer reply received by email", icon: Mail };
  }

  if (entry.fieldChanged === "relatedReport") {
    return { text: entry.newValue ?? "Related issue reported", icon: Users };
  }

  if (entry.fieldChanged === "attachment") {
    return { text: `Attachment added: ${entry.newValue ?? "file"}`, icon: Paperclip };
  }

  return { text: `${titleCase(entry.fieldChanged)} changed`, icon: History };
}
