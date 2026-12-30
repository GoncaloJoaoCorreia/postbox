# docker

`Dockerfile` builds the single-container image: a Node stage builds the SPA, a Gradle
stage packages the `postbox.jar` fat jar with the SPA embedded as static resources, and
a slim JRE stage runs it (API + SPA on one port, SQLite on the `/data` volume, all
config via env vars). Build from the repo root:

```sh
docker build -f docker/Dockerfile -t postbox .
```

The image is published to GHCR as `ghcr.io/<owner>/postbox` on `v*` tags by
`.github/workflows/docker-publish.yml`.

To run the published image without typing the `docker run` flags, use the
bundled `docker-compose.yml` (named `postbox-data` volume, env section with a
required `JWT_SECRET` — see the quick start in the root `README.md`):

```sh
cd docker
echo "JWT_SECRET=$(openssl rand -hex 32)" > .env
docker compose up -d
```

## TrueNAS SCALE / HexOS

`truenas-hexos.yml` is a custom app compose file for TrueNAS SCALE (and HexOS,
which runs TrueNAS underneath). It runs both the web app and the MCP server:

- **postbox** — web UI + API on port `8080`, SQLite persisted to `/mnt/user/appdata/postbox/data`
- **postbox-mcp** — MCP server (streamable HTTP) on port `8081`

### Deploy on HexOS / TrueNAS SCALE

1. In TrueNAS, go to **Apps** → **Discover Apps** → **Custom App** (or "Install via YAML").
2. Paste the contents of `truenas-hexos.yml`.
3. Set the `JWT_SECRET` environment variable to a random 64-character hex string
   (generate one with `openssl rand -hex 32`).
4. Ensure the host path `/mnt/user/appdata/postbox/data` exists and is writable
   (TrueNAS creates it automatically on first deploy).
5. Deploy. The app is reachable at `http://<truenas-ip>:8080` and the MCP
   server at `http://<truenas-ip>:8081`.

### MCP client configuration

Point your MCP client at `http://<truenas-ip>:8081/mcp`. The server uses
OAuth 2.0 — clients register via `POST /oauth/register`, authorize via
`GET /oauth/authorize`, and exchange tokens at `POST /oauth/token`.
See [docs/mcp-server.md](../docs/mcp-server.md) for the full flow.
