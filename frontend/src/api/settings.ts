import { apiClient } from "./client";
import type { EmailSettings, GeneralSettings, NotificationSettings } from "./types";

export const generalSettingsApi = {
  get: () => apiClient.get<GeneralSettings>("/api/settings/general"),
  update: (payload: GeneralSettings) => apiClient.put<GeneralSettings>("/api/settings/general", payload),
};

export const notificationSettingsApi = {
  get: () => apiClient.get<NotificationSettings>("/api/settings/notifications"),
  update: (payload: NotificationSettings) =>
    apiClient.put<NotificationSettings>("/api/settings/notifications", payload),
};

export const emailSettingsApi = {
  get: () => apiClient.get<EmailSettings>("/api/settings/email"),
};
