# Roam & Frame (microservices)

Microservice version of [roam-and-frame](https://github.com/liliiakhranovska/roam-and-frame) (the monolith
stays unchanged as the reference). One repository, one Gradle build, one Spring Boot application and one
database per service.

Docs: `docs/decisions.md` (settled and open decisions), `docs/architecture/` (target architecture draft).

## Prerequisites (one-time)

- **JDK 21** (Gradle itself comes with the wrapper, `./gradlew`)
- **Docker runtime: Colima**
- **Compose plugin**
- **First Colima start** - CPU/memory are remembered, later a plain `colima start` is enough
  ```sh
  colima start --cpu 2 --memory 2
  ```
  An existing VM from the monolith project can be reused.

## Layout

```
build-logic/   shared Gradle plugins: `roamandframe.spring-service` (every service),
               `roamandframe.spring-library` (library modules), `roamandframe.spring-ai` (Spring AI version)
libs/          library modules compiled into services, not services themselves (`mcp-support`)
services/      <name>-service, one folder per service
api-gateway/   routing, authentication, token signing
deploy/        local infrastructure (compose.yaml, Postgres init script)
docs/          decisions, architecture
```

New service: add the folder under `services/`, apply the plugin in its `build.gradle`, add
`include 'services:<name>-service'` to `settings.gradle`.

## IntelliJ

Open the `build.gradle` file as a project (each service becomes a module). Run configuration per service:

- **Working directory: `$PROJECT_DIR$`**
- **VM options: `-Duser.timezone=UTC -Xmx256m`**
- **Env variables:** none needed yet (see Configuration)

## Local start

Docker Compose is **not** started by the application (one shared Postgres for all services).

1. `colima start` - once per session / after reboot
2. `docker compose -f deploy/compose.yaml up -d` - Postgres and Mailpit
3. Run the service(s) you work on in IntelliJ, or `./gradlew :services:<name>-service:bootRun`
4. Check: `curl localhost:<port>/actuator/health` → `{"status":"UP"}`

Run only the services you need. Do not run this project and the monolith at the same time (same ports:
5432, 1025, 8025).

## Services and ports

| Service | Port | Database |
|---|---|---|
| api-gateway | 8080 | none |
| notification-service | 8081 | none |
| inventory-service | 8082 | inventory |
| payment-service | 8083 | payment |
| catalog-service | 8084 | catalog |
| customer-service | 8085 | customer |
| cart-service | 8086 | cart |
| shipping-service | 8087 | shipping |
| order-service | 8088 | orders |
| checkout-service | 8089 | checkout |
| AI assistant (separate repository) | 8091 | `assistant`, in its own Postgres (port 5433, started from that repository) |

`api-gateway`, `notification-service`, `inventory-service`, `payment-service`, `catalog-service`, `customer-service` and `cart-service` are ported; `shipping-service` and `order-service` are written but not verified yet. The other services are added as they are ported from the monolith.

The MCP tools and the catalog and order filters are checked by hand in Postman only; they have no automated tests yet.

## MCP tools for AI agents

The services that own the data an AI agent may read serve their own MCP endpoint: `POST /mcp` on the service's
port (stateless MCP over HTTP, JSON-RPC 2.0). There is no separate MCP server. The tools are read-only (no cart
changes, no checkout) and call the service's own Service layer directly.

- Every request must carry `Authorization: Bearer <token>` (from `POST /api/v1/auth/token`); without a valid token
  the answer is 401. The gateway has no route for `/mcp`.
- The services need `JWT_PUBLIC_KEY`, as for their REST endpoints
- There is no `Mcp-Session-Id`: call `initialize`, `tools/list` and `tools/call`, with the token on each request

| Tool | Service | Purpose |
|---|---|---|
| `search_products` | catalog-service (8084) | filtered product search |
| `get_product` | catalog-service (8084) | one product with all attributes and stock |
| `compare_products` | catalog-service (8084) | 2 to 5 products, full details |
| `get_catalog_filters` | catalog-service (8084) | valid categories, brands, price range |
| `get_profile` | customer-service (8085) | the customer's profile and address |
| `get_cart` | cart-service (8086) | the customer's cart |
| `list_orders` | order-service (8088) | the customer's orders, filtered by date, status, total, SKU |
| `get_order` | order-service (8088) | one order with items and shipment |

Try it in Postman, for example against `http://localhost:8085/mcp`: `initialize`, `tools/list`, `tools/call`.

### Adding MCP tools to a service

The shared code is in `libs/mcp-support`; a service needs only:

1. `build.gradle`: `id 'roamandframe.spring-ai'` in `plugins`, and `implementation project(':libs:mcp-support')`
2. `application.properties`: `spring.ai.mcp.server.name=<service>`, `spring.ai.mcp.server.protocol=STATELESS`,
   `spring.ai.mcp.server.type=SYNC` (and `mcp.max-items` if a tool returns a list)
3. `SecurityConfig`: `/mcp` and `/mcp/**` must be `authenticated()`
4. A `@Component` with `@McpTool` methods next to the controller. A tool that works on the customer's own data
   takes an `McpTransportContext` parameter and gets the customer with `McpCustomer.id(context)`: never as a tool
   argument (the catalog tools are not per customer). Call the Service directly. If the REST controller validates
   the same input, move the rules into one factory class that both use.
5. In the assistant: one more entry in `mcp_servers()` and a URL setting

## AI assistant

The assistant lives in its own repository,
[roam-and-frame-ai-assistant](https://github.com/liliiakhranovska/roam-and-frame-ai-assistant) (Python; setup in its
README). It answers customer questions using the services' MCP tools and keeps them in conversations, so
follow-up questions work.

- Through the gateway, all with a bearer token: `POST http://localhost:8080/api/v1/assistant/ask` (optional
  `conversationId`), `GET /api/v1/assistant/conversations`, `GET` and `DELETE /api/v1/assistant/conversations/{id}`
- Conversations are stored in the assistant's own Postgres, which is not the one in `deploy/compose.yaml`
- The gateway route points to `ASSISTANT_URL` (default `http://127.0.0.1:8091`)
- The assistant needs the same `JWT_PUBLIC_KEY` as the services

## Configuration

Anything that can differ between environments is an environment variable with a local default:
`${VARIABLE:local-default}`, e.g. `server.port=${SERVER_PORT:8081}`. Locally nothing needs to be set.
Secrets (`JWT_PRIVATE_KEY` in the gateway, `JWT_PUBLIC_KEY` in services that verify tokens) have no default
and are never committed.

### Token keys (one-time, local)

The gateway signs tokens with RS256. Generate the key pair once, from the repo root (`.local/` is git-ignored):
```sh
mkdir -p .local/keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out .local/keys/private.pem
openssl pkcs8 -topk8 -nocrypt -in .local/keys/private.pem -outform DER | base64 | tr -d '\n' > .local/keys/private.b64
openssl rsa -in .local/keys/private.pem -pubout -outform DER | base64 | tr -d '\n' > .local/keys/public.b64
```
In the gateway's IntelliJ run configuration set the environment variables
`JWT_PRIVATE_KEY=<contents of private.b64>;JWT_PUBLIC_KEY=<contents of public.b64>` (each on one line). Services
that verify tokens (so far `catalog-service`, `customer-service`, `cart-service` and `order-service`) get only `JWT_PUBLIC_KEY`. Neither the gateway nor such a service
starts without its variables.

### Gateway

Login: `POST localhost:8080/api/v1/auth/token` with `{"email": ..., "password": ...}` (sample customers: see
`services/customer-service/seed/seed.sql`, password `password`). Send the returned `accessToken` as
`Authorization: Bearer <token>`. A route per service is added in `api-gateway/src/main/resources/application.properties`
when the service is ported; `/internal/**` is never reachable through the gateway.

## Local database

One Postgres server; one database and user per service, created by `deploy/postgres/init/01-databases.sql`
on the first start with an empty volume.

| Setting | Value |
|---|---|
| Host | localhost:5432 |
| Admin | postgres / postgres |
| Service | database `<name>`, user `<name>_svc`, password `<name>` (order: `orders` / `orders_svc` / `orders`) |

Commands (from the repo root):
- `docker compose -f deploy/compose.yaml ps` / `logs postgres` - status and logs
- `docker compose -f deploy/compose.yaml exec postgres psql -U postgres -d <database>` - connect
- `docker compose -f deploy/compose.yaml down` - stop (data kept); `down -v` also deletes the data and reruns
  the init script on the next start

## Database schema

Flyway per service: `services/<name>-service/src/main/resources/db/migration` (`V<n>__description.sql`),
applied when the service starts. Never edit a migration that has already run - add `V<n+1>`.
Hibernate only validates (`ddl-auto=validate`).

Sample data: `services/<name>-service/seed/seed.sql` (safe to rerun) and `cleanup.sql` (deletes all data of the
service). Run from the repo root, after the service has started once (Flyway creates the tables):
```sh
docker compose -f deploy/compose.yaml exec -T postgres psql -U <name>_svc -d <name> -v ON_ERROR_STOP=1 < services/<name>-service/seed/seed.sql
```
