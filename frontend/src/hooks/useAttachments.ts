import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { attachmentsApi } from "../api/attachments";

export function useAttachmentsQuery(ticketId: number) {
  return useQuery({
    queryKey: ["ticket-attachments", ticketId],
    queryFn: () => attachmentsApi.list(ticketId),
    enabled: Number.isFinite(ticketId),
  });
}

export function useUploadAttachmentMutation(ticketId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      file,
      uploadedByUserId,
      onProgress,
    }: {
      file: File;
      uploadedByUserId: number | undefined;
      onProgress: (percent: number) => void;
    }) => attachmentsApi.upload(ticketId, file, uploadedByUserId, onProgress),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["ticket-attachments", ticketId] });
    },
  });
}

export function useDeleteAttachmentMutation(ticketId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (attachmentId: number) => attachmentsApi.remove(ticketId, attachmentId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["ticket-attachments", ticketId] });
    },
  });
}
