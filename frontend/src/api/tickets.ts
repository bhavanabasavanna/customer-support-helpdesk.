import { apiClient } from "./client";
import type {
  Comment,
  CreateTicketPayload,
  EmailLogEntry,
  Ticket,
  TicketFiltersState,
  TicketHistoryEntry,
  TicketPriority,
  TicketStatus,
} from "./types";

function buildQuery(filters: TicketFiltersState): string {
  const params = new URLSearchParams();
  if (filters.status) params.set("status", filters.status);
  if (filters.priority) params.set("priority", filters.priority);
  if (filters.assignedAgentId) params.set("assignedAgentId", String(filters.assignedAgentId));
  if (filters.source) params.set("source", filters.source);
  const query = params.toString();
  return query ? `?${query}` : "";
}

export const ticketsApi = {
  list: (filters: TicketFiltersState = {}) =>
    apiClient.get<Ticket[]>(`/api/tickets${buildQuery(filters)}`),

  getById: (id: number) => apiClient.get<Ticket>(`/api/tickets/${id}`),

  create: (payload: CreateTicketPayload) => apiClient.post<Ticket>("/api/tickets", payload),

  assign: (id: number, assignedAgentId: number) =>
    apiClient.patch<Ticket>(`/api/tickets/${id}/assign`, { assignedAgentId }),

  updateStatus: (id: number, status: TicketStatus) =>
    apiClient.patch<Ticket>(`/api/tickets/${id}/status`, { status }),

  updatePriority: (id: number, priority: TicketPriority) =>
    apiClient.patch<Ticket>(`/api/tickets/${id}/priority`, { priority }),

  listComments: (id: number) => apiClient.get<Comment[]>(`/api/tickets/${id}/comments`),

  addComment: (id: number, authorId: number, message: string, isInternal: boolean) =>
    apiClient.post<Comment>(`/api/tickets/${id}/comments`, { authorId, message, isInternal }),

  listHistory: (id: number) => apiClient.get<TicketHistoryEntry[]>(`/api/tickets/${id}/history`),

  listEmailLogs: (id: number) => apiClient.get<EmailLogEntry[]>(`/api/tickets/${id}/email-logs`),
};
