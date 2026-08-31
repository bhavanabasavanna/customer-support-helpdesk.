import { useQuery } from "@tanstack/react-query";
import { usersApi } from "../api/users";

export function useUsersQuery() {
  return useQuery({
    queryKey: ["users"],
    queryFn: usersApi.list,
    staleTime: 60_000,
  });
}

export function useCustomers() {
  const { data, ...rest } = useUsersQuery();
  return { data: data?.filter((u) => u.role === "CUSTOMER"), ...rest };
}

export function useAgents() {
  const { data, ...rest } = useUsersQuery();
  return { data: data?.filter((u) => u.role === "SUPPORT_AGENT" || u.role === "ADMIN"), ...rest };
}
