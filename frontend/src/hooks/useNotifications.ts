import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { notificationsApi } from "../api/notifications";
import { useAuth } from "./useAuth";

export function useNotificationsQuery() {
  const { user } = useAuth();
  return useQuery({
    queryKey: ["notifications"],
    queryFn: notificationsApi.list,
    enabled: Boolean(user),
    refetchInterval: 30_000,
  });
}

export function useMarkNotificationReadMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => notificationsApi.markRead(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["notifications"] });
    },
  });
}
