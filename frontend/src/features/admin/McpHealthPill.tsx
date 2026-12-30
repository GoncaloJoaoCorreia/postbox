import { useMcpHealth } from "./useMcpHealth";

const styles: Record<string, { label: string; className: string }> = {
  up: { label: "MCP: up", className: "mcp-pill mcp-pill-up" },
  down: { label: "MCP: down", className: "mcp-pill mcp-pill-down" },
  unconfigured: { label: "MCP: not configured", className: "mcp-pill mcp-pill-unconfigured" },
};

export function McpHealthPill() {
  const query = useMcpHealth();
  if (query.isPending) return null;
  const status = query.data?.status ?? "unconfigured";
  const style = styles[status] ?? styles.unconfigured;
  return <span className={style.className}>{style.label}</span>;
}
