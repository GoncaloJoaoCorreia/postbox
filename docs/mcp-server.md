# MCP Server

postbox ships an MCP (Model Context Protocol) server alongside the REST API, so
AI agents can list, add, inspect and refresh parcels on behalf of a logged-in user.

## Architecture

- New `:mcp-server` Kotlin module — a thin client of the existing REST API, zero changes
  to `:backend` (except the read-only health proxy in the admin section).
- Six parcel tools: `list_parcels`, `add_parcel`, `detect_carrier`, `get_parcel`,
  `get_parcel_events`, `refresh_parcel`.
- Two transports: **stdio** (local desktop clients) and **streamable HTTP** (hosted/remote).
- Auth: OAuth 2.0 authorization server inside the MCP module, sharing `JWT_SECRET` with the
  backend. Access tokens are HS256 JWTs (`sub` = userId) forwarded to the backend on every
  call, so parcels are owned by the calling user.

## Configuration (env vars)

| Var | Default | Description |
|-----|---------|-------------|
| `MCP_TRANSPORT` | `stdio` | `stdio` or `http` |
| `MCP_PORT` | `8081` | HTTP transport port |
| `POSTBOX_BASE_URL` | `http://localhost:8080` | Backend base URL |
| `JWT_SECRET` | — | Shared with the backend (required for HTTP mode) |
| `POSTBOX_USER_TOKEN` | — | User JWT for stdio mode (no OAuth dance) |

## stdio setup (local desktop clients, e.g. Claude Desktop)

```json
{
  "mcpServers": {
    "postbox": {
      "command": "java",
      "args": ["-jar", "/app/postbox-mcp.jar"],
      "env": {
        "MCP_TRANSPORT": "stdio",
        "POSTBOX_BASE_URL": "http://localhost:8080",
        "POSTBOX_USER_TOKEN": "<user JWT from POST /api/v1/auth/login>"
      }
    }
  }
}
```

## Streamable HTTP setup (hosted/remote agents)

Run with `MCP_TRANSPORT=http`. External MCP clients authenticate via OAuth 2.0:

1. **Dynamic client registration** — `POST /oauth/register` with `{"redirect_uris": [...]}`.
2. **Authorize** — `GET /oauth/authorize?client_id=…&redirect_uri=…&code_challenge=…&code_challenge_method=S256`
   (login page, credentials verified against the backend).
3. **Token exchange** — `POST /oauth/token` with `grant_type=authorization_code`, `code`, `code_verifier`, `client_id`.
4. **Refresh** — `POST /oauth/token` with `grant_type=refresh_token`, `refresh_token`, `client_id`.
5. **Call tools** — `POST /mcp` with `Authorization: Bearer <access_token>` and JSON-RPC body.

Well-known metadata: `GET /.well-known/oauth-authorization-server` (RFC 8414) and
`GET /.well-known/oauth-protected-resource` (RFC 9728).

## Docker compose deployment

```yaml
services:
  postbox:
    image: ghcr.io/goncalojoaocorreia/postbox:latest
    ports: ["8080:8080"]
    environment:
      JWT_SECRET: ${JWT_SECRET}
      MCP_BASE_URL: http://postbox-mcp:8081
  postbox-mcp:
    image: ghcr.io/goncalojoaocorreia/postbox:latest
    command: ["java", "-jar", "/app/postbox-mcp.jar"]
    ports: ["8081:8081"]
    environment:
      JWT_SECRET: ${JWT_SECRET}
      MCP_TRANSPORT: http
      MCP_PORT: 8081
      POSTBOX_BASE_URL: http://postbox:8080
```

Single-container `docker run` is unchanged (backend only, no MCP service).
