import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { assignmentSettingsApi } from "../api/assignmentSettings";
import type { AssignmentMode } from "../api/types";

export function useAssignmentSettingsQuery() {
  return useQuery({
    queryKey: ["assignment-settings"],
    queryFn: assignmentSettingsApi.get,
  });
}

export function useUpdateAssignmentSettingsMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (mode: AssignmentMode) => assignmentSettingsApi.update(mode),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["assignment-settings"] });
    },
  });
}
