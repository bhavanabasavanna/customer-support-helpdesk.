import { apiClient } from "./client";
import type { AssignmentMode, AssignmentSettings } from "./types";

export const assignmentSettingsApi = {
  get: () => apiClient.get<AssignmentSettings>("/api/settings/assignment"),
  update: (mode: AssignmentMode) => apiClient.put<AssignmentSettings>("/api/settings/assignment", { mode }),
};
