import { useQuery } from "@tanstack/react-query";
import { useApi } from "../../api/ApiContext";

export const mcpHealthQueryKey = ["mcp", "health"];

export function useMcpHealth() {
  const api = useApi();
  return useQuery({ queryKey: mcpHealthQueryKey, queryFn: () => api.getMcpHealth(), refetchInterval: 30000 });
}
