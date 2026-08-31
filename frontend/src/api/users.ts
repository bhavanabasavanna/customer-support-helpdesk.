import { apiClient } from "./client";
import type { UserSummary } from "./types";

export const usersApi = {
  list: () => apiClient.get<UserSummary[]>("/api/users"),
};
