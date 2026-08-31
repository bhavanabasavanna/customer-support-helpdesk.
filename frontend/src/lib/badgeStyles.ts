import type { TicketPriority, TicketSource, TicketStatus } from "../api/types";

// Translucent tint style: a low-opacity accent background + matching ring + full-strength
// accent text, so every badge reads clearly against the light card surfaces.
// "Muted" tints toward the brand's Slate (--av-slate, #4A5568) rather than a plain overlay, so
// Closed/Low/Web read as a deliberate gray accent, not just "no color set".
const MUTED = "bg-brand-gray/10 text-brand-gray ring-1 ring-inset ring-brand-gray/25";

// Priority ramp: gray -> amber -> violet, then CRITICAL breaks out into semantic red on purpose
// (danger must never be a palette/brand color, or a user could mistake "on-brand" for "on fire").
// HIGH uses the secondary brand violet rather than a second warm tone, so it reads as "elevated"
// without competing with MEDIUM's amber or CRITICAL's red.
export const PRIORITY_STYLES: Record<TicketPriority, string> = {
  LOW: MUTED,
  MEDIUM: "bg-brand-amber/10 text-brand-amber ring-1 ring-inset ring-brand-amber/30",
  HIGH: "bg-brand-violet/10 text-brand-violet ring-1 ring-inset ring-brand-violet/30",
  CRITICAL: "bg-brand-red/10 text-brand-red ring-1 ring-inset ring-brand-red/30",
};

// Status colors follow the exact mapping requested: Open=cyan, Assigned=purple,
// In Progress=amber, Resolved=green, Closed=gray/slate, Critical=red. Waiting-for-customer isn't
// part of that explicit list - it shares In Progress's amber as the closest "active, not urgent"
// cousin rather than inventing a seventh accent hue.
export const STATUS_STYLES: Record<TicketStatus, string> = {
  OPEN: "bg-brand-cyan/10 text-brand-cyan ring-1 ring-inset ring-brand-cyan/30",
  ASSIGNED: "bg-brand-purple/10 text-brand-purple ring-1 ring-inset ring-brand-purple/30",
  IN_PROGRESS: "bg-brand-amber/10 text-brand-amber ring-1 ring-inset ring-brand-amber/30",
  WAITING_FOR_CUSTOMER: "bg-brand-amber/10 text-brand-amber ring-1 ring-inset ring-brand-amber/30",
  RESOLVED: "bg-brand-green/10 text-brand-green ring-1 ring-inset ring-brand-green/30",
  CLOSED: MUTED,
};

export const STATUS_DOT: Record<TicketStatus, string> = {
  OPEN: "bg-brand-cyan",
  ASSIGNED: "bg-brand-purple",
  IN_PROGRESS: "bg-brand-amber",
  WAITING_FOR_CUSTOMER: "bg-brand-amber",
  RESOLVED: "bg-brand-green",
  CLOSED: "bg-brand-gray",
};

export const PRIORITY_DOT: Record<TicketPriority, string> = {
  LOW: "bg-brand-gray",
  MEDIUM: "bg-brand-amber",
  HIGH: "bg-brand-violet",
  CRITICAL: "bg-brand-red",
};

export const SOURCE_STYLES: Record<TicketSource, string> = {
  WEB: MUTED,
  EMAIL: "bg-brand-purple/10 text-brand-purple ring-1 ring-inset ring-brand-purple/30",
};
