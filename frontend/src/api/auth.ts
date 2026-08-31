import { apiClient } from "./client";
import type { InvitationValidation, LoginPayload, LoginResponse, UserSummary } from "./types";

export const authApi = {
  login: (payload: LoginPayload) => apiClient.post<LoginResponse>("/api/auth/login", payload),
  me: () => apiClient.get<UserSummary>("/api/auth/me"),
  validateInvitation: (token: string) =>
    apiClient.get<InvitationValidation>(`/api/auth/invitations/validate?token=${encodeURIComponent(token)}`),
  acceptInvitation: (token: string, password: string) =>
    apiClient.post<void>("/api/auth/invitations/accept", { token, password }),
};
