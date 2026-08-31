export type Role = "ADMIN" | "SUPPORT_AGENT" | "CUSTOMER";

export type TicketStatus =
  | "OPEN"
  | "ASSIGNED"
  | "IN_PROGRESS"
  | "WAITING_FOR_CUSTOMER"
  | "RESOLVED"
  | "CLOSED";

export type TicketPriority = "LOW" | "MEDIUM" | "HIGH" | "CRITICAL";

export type TicketSource = "WEB" | "EMAIL";

export const TICKET_SOURCES: TicketSource[] = ["WEB", "EMAIL"];

export const TICKET_STATUSES: TicketStatus[] = [
  "OPEN",
  "ASSIGNED",
  "IN_PROGRESS",
  "WAITING_FOR_CUSTOMER",
  "RESOLVED",
  "CLOSED",
];

export const TICKET_PRIORITIES: TicketPriority[] = ["LOW", "MEDIUM", "HIGH", "CRITICAL"];

export interface UserSummary {
  id: number;
  name: string;
  email: string;
  role: Role;
}

export interface ReporterSummary {
  id: number;
  name: string;
  email: string;
  reportedAt: string;
}

export interface Ticket {
  id: number;
  ticketNumber: string;
  subject: string;
  description: string;
  customer: UserSummary;
  assignedAgent: UserSummary | null;
  category: string | null;
  priority: TicketPriority;
  status: TicketStatus;
  source: TicketSource;
  createdAt: string;
  updatedAt: string;
  resolvedAt: string | null;
  closedAt: string | null;
  additionalReporterCount: number;
  additionalReporters: ReporterSummary[];
  possibleDuplicateOfTicketId: number | null;
  possibleDuplicateOfTicketNumber: string | null;
  isRead: boolean;
}

export interface UpdateTicketPayload {
  subject: string;
  description: string;
  category?: string | null;
  priority: TicketPriority;
  status: TicketStatus;
  assignedAgentId?: number | null;
}

export type MessageDirection = "INBOUND" | "OUTBOUND";
export type MessageType = "EMAIL" | "PUBLIC_REPLY" | "INTERNAL_NOTE";

export interface Comment {
  id: number;
  author: UserSummary;
  message: string;
  isInternal: boolean;
  direction: MessageDirection;
  messageType: MessageType;
  createdAt: string;
}

export interface Attachment {
  id: number;
  fileName: string;
  contentType: string;
  fileSize: number;
  uploadedBy: UserSummary | null;
  createdAt: string;
}

export type EmailStatus = "PENDING" | "SENT" | "FAILED";

export interface EmailLogEntry {
  id: number;
  recipientEmail: string;
  subject: string;
  status: EmailStatus;
  errorMessage: string | null;
  createdAt: string;
  sentAt: string | null;
}

export interface TicketHistoryEntry {
  id: number;
  fieldChanged: string;
  oldValue: string | null;
  newValue: string | null;
  changedBy: UserSummary | null;
  changedAt: string;
}

export interface ApiErrorBody {
  status: number;
  error: string;
  message: string;
  path: string;
  timestamp: string;
  fieldErrors: Record<string, string> | null;
}

export interface CreateTicketPayload {
  subject: string;
  description: string;
  requesterEmail: string;
  requesterName?: string;
  assignedAgentId?: number;
  category?: string;
  priority: TicketPriority;
}

export interface LoginPayload {
  email: string;
  password: string;
  rememberMe: boolean;
}

export interface LoginResponse {
  token: string;
  user: UserSummary;
}

export type AgentStatus = "INVITED" | "ACTIVE" | "INACTIVE";

export interface Agent {
  id: number;
  name: string;
  email: string;
  role: Role;
  active: boolean;
  status: AgentStatus;
  openTicketCount: number;
  createdAt: string;
}

export interface CreateAgentPayload {
  name: string;
  email: string;
  role: Role;
}

export interface UpdateAgentPayload {
  name?: string;
  email?: string;
  role?: Role;
  active?: boolean;
  password?: string;
}

export interface AgentInvitationResult {
  agent: Agent;
  invitationEmailSent: boolean;
  emailError: string | null;
}

export interface InvitationValidation {
  valid: boolean;
  name: string | null;
  email: string | null;
  reason: string | null;
}

export type NotificationType = "NEW_TICKET" | "ASSIGNED" | "AUTO_ASSIGNED";

export interface AppNotification {
  id: number;
  type: NotificationType;
  title: string;
  message: string;
  ticketId: number | null;
  ticketNumber: string | null;
  isRead: boolean;
  createdAt: string;
}

export type AssignmentMode = "MANUAL" | "ROUND_ROBIN";

export interface AssignmentSettings {
  mode: AssignmentMode;
}

export interface GeneralSettings {
  supportDeskName: string;
  organizationName: string;
  supportEmail: string | null;
  defaultTimezone: string;
}

export interface NotificationSettings {
  notifyAgentOnAssignment: boolean;
  notifyCustomerOnTicketCreated: boolean;
  notifyCustomerOnAgentReply: boolean;
  notifyCustomerOnResolved: boolean;
  notifyCustomerOnClosed: boolean;
  notifyReporterOnLinkedReport: boolean;
}

export interface EmailSettings {
  provider: string;
  supportMailbox: string | null;
  configured: boolean;
  pollIntervalMs: number;
}

export interface TicketFiltersState {
  status?: TicketStatus;
  priority?: TicketPriority;
  assignedAgentId?: number;
  source?: TicketSource;
}

// Mirrors the backend's default allow-list (AttachmentProperties). This is a UX nicety for
// instant feedback only - the backend is the real enforcement point and is authoritative,
// including when its configured max size differs from the default shown here.
export const ALLOWED_ATTACHMENT_TYPES: Record<string, string> = {
  "application/pdf": "PDF",
  "image/png": "PNG",
  "image/jpeg": "JPEG",
  "text/plain": "TXT",
  "text/csv": "CSV",
  "application/vnd.openxmlformats-officedocument.wordprocessingml.document": "DOCX",
  "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet": "XLSX",
};

export const DEFAULT_MAX_ATTACHMENT_SIZE_BYTES = 10 * 1024 * 1024;
