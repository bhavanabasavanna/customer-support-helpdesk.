import { useMutation, useQuery } from "@tanstack/react-query";
import { authApi } from "../api/auth";

export function useValidateInvitationQuery(token: string) {
  return useQuery({
    queryKey: ["invitation", token],
    queryFn: () => authApi.validateInvitation(token),
    enabled: Boolean(token),
    retry: false,
  });
}

export function useAcceptInvitationMutation() {
  return useMutation({
    mutationFn: ({ token, password }: { token: string; password: string }) =>
      authApi.acceptInvitation(token, password),
  });
}
