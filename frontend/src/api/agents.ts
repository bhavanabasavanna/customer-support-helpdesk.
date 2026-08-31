import { apiClient } from "./client";
import type { Agent, AgentInvitationResult, CreateAgentPayload, UpdateAgentPayload } from "./types";

export const agentsApi = {
  list: () => apiClient.get<Agent[]>("/api/agents"),
  create: (payload: CreateAgentPayload) => apiClient.post<AgentInvitationResult>("/api/agents", payload),
  update: (id: number, payload: UpdateAgentPayload) => apiClient.patch<Agent>(`/api/agents/${id}`, payload),
  resendInvite: (id: number) => apiClient.post<AgentInvitationResult>(`/api/agents/${id}/resend-invite`),
};
