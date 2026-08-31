import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { emailSettingsApi, generalSettingsApi, notificationSettingsApi } from "../api/settings";
import type { GeneralSettings, NotificationSettings } from "../api/types";

export function useGeneralSettingsQuery() {
  return useQuery({
    queryKey: ["general-settings"],
    queryFn: generalSettingsApi.get,
  });
}

export function useUpdateGeneralSettingsMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: GeneralSettings) => generalSettingsApi.update(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["general-settings"] });
    },
  });
}

export function useNotificationSettingsQuery() {
  return useQuery({
    queryKey: ["notification-settings"],
    queryFn: notificationSettingsApi.get,
  });
}

export function useUpdateNotificationSettingsMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: NotificationSettings) => notificationSettingsApi.update(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["notification-settings"] });
    },
  });
}

export function useEmailSettingsQuery() {
  return useQuery({
    queryKey: ["email-settings"],
    queryFn: emailSettingsApi.get,
  });
}
