import { apiClient } from "./client";
import type { AppNotification } from "./types";

export const notificationsApi = {
  list: () => apiClient.get<AppNotification[]>("/api/notifications"),
  markRead: (id: number) => apiClient.patch<AppNotification>(`/api/notifications/${id}/read`),
};
