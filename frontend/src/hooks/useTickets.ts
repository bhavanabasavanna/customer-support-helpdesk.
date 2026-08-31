import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ticketsApi } from "../api/tickets";
import type {
  CreateTicketPayload,
  TicketFiltersState,
  TicketPriority,
  TicketStatus,
} from "../api/types";

export function useTicketsQuery(filters: TicketFiltersState) {
  return useQuery({
    queryKey: ["tickets", filters],
    queryFn: () => ticketsApi.list(filters),
  });
}

export function useTicketQuery(id: number) {
  return useQuery({
    queryKey: ["ticket", id],
    queryFn: () => ticketsApi.getById(id),
    enabled: Number.isFinite(id),
  });
}

export function useTicketHistoryQuery(id: number) {
  return useQuery({
    queryKey: ["ticket-history", id],
    queryFn: () => ticketsApi.listHistory(id),
    enabled: Number.isFinite(id),
  });
}

export function useTicketCommentsQuery(id: number) {
  return useQuery({
    queryKey: ["ticket-comments", id],
    queryFn: () => ticketsApi.listComments(id),
    enabled: Number.isFinite(id),
  });
}

export function useEmailLogsQuery(id: number) {
  return useQuery({
    queryKey: ["ticket-email-logs", id],
    queryFn: () => ticketsApi.listEmailLogs(id),
    enabled: Number.isFinite(id),
  });
}

export function useCreateTicketMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (payload: CreateTicketPayload) => ticketsApi.create(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["tickets"] });
    },
  });
}

function invalidateTicket(queryClient: ReturnType<typeof useQueryClient>, id: number) {
  queryClient.invalidateQueries({ queryKey: ["ticket", id] });
  queryClient.invalidateQueries({ queryKey: ["ticket-history", id] });
  queryClient.invalidateQueries({ queryKey: ["ticket-email-logs", id] });
  queryClient.invalidateQueries({ queryKey: ["tickets"] });
}

export function useAssignTicketMutation(id: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (assignedAgentId: number) => ticketsApi.assign(id, assignedAgentId),
    onSuccess: () => invalidateTicket(queryClient, id),
  });
}

export function useUpdateStatusMutation(id: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (status: TicketStatus) => ticketsApi.updateStatus(id, status),
    onSuccess: () => invalidateTicket(queryClient, id),
  });
}

export function useUpdatePriorityMutation(id: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (priority: TicketPriority) => ticketsApi.updatePriority(id, priority),
    onSuccess: () => invalidateTicket(queryClient, id),
  });
}

export function useAddCommentMutation(id: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      authorId,
      message,
      isInternal,
    }: {
      authorId: number;
      message: string;
      isInternal: boolean;
    }) => ticketsApi.addComment(id, authorId, message, isInternal),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["ticket-comments", id] });
      queryClient.invalidateQueries({ queryKey: ["ticket-history", id] });
      queryClient.invalidateQueries({ queryKey: ["ticket-email-logs", id] });
    },
  });
}
