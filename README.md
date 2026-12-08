# API Gateway — MeMap

HTTP entry point for MeMap's six backend services, implemented with **Spring Cloud Gateway Server Web MVC**. Port **8090**, with no servlet context prefix or application database.

Current manifests: Java 21, Spring Boot **4.0.2**, Spring Cloud **2025.1.0**, and SpringDoc **2.8.10**. This is the servlet/MVC gateway, not the reactive WebFlux gateway. This README was checked against workspace source on 2026-10-22.

## Routes

[application.yml](src/main/resources/application.yml) defines these routes. Target URIs are service roots, without the path prefix appended.

| Path predicate | Environment variable | Host-run default | Forwarded path |
| --- | --- | --- | --- |
| `/profile/**` | `PROFILE_SERVICE_URI` | `http://localhost:8082` | Unchanged |
| `/roadmap/**` | `ROADMAP_SERVICE_URI` | `http://localhost:8083` | `/roadmap/...` becomes `/road-map/...` |
| `/ai/**` | `AI_SERVICE_URI` | `http://localhost:8085` | Unchanged |
| `/notification/**` | `NOTIFICATION_SERVICE_URI` | `http://localhost:8091` | Unchanged |
| `/payment/**` | `PAYMENT_SERVICE_URI` | `http://localhost:8087` | Unchanged |
| `/storage/**` | `STORAGE_SERVICE_URI` | `http://localhost:8088` | Unchanged |

For example, `GET /roadmap/api/roadmap/accessible` is forwarded to Roadmap's `/road-map/api/roadmap/accessible`. Learning/quiz APIs run inside Roadmap and also use the `/roadmap/` gateway prefix. There is no separate `/learning/**` route, despite the legacy `LEARNING_SERVICE_URI` setting passed by root Compose.

Hocuspocus WebSocket traffic goes directly to its port 1234; it has no route in this YAML. MinIO, Keycloak, and Spring Boot Admin are also accessed separately.

## Security behavior

[SecurityConfig.java](src/main/java/com/memap/apigateway/config/security/SecurityConfig.java) has two ordered filter chains:

1. Explicit Swagger/OpenAPI paths are permitted by a higher-priority chain that does not run JWT authentication.
2. Other requests use Keycloak JWT validation, with specific public exceptions; all remaining paths require authentication.

The normal chain's public patterns are:

```text
/actuator/**
/profile/authentication/login
/profile/authentication/refresh-token
/profile/users/register
/profile/users/forgot-password
/profile/invitations/accept
/profile/invitations/validate
/storage/file/*/access
/payment/webhooks/**
```

An allowed gateway path does not create a downstream endpoint or bypass downstream method rules. Profile currently has no login/refresh controller, and `/users/register` is blocked by its `denyAll()` method rule. Conversely, downstream public Actuator or Roadmap public APIs are not automatically public through Gateway: the gateway does not allow `/*/actuator/**` or `/roadmap/api/roadmap/public/**` anonymously.

Internal API-key endpoints still require JWT at Gateway unless listed above; API-key-only service calls use the direct downstream address.

Token resolution order is `Authorization: Bearer ...`, then the `token` query parameter (used by browser SSE clients), then cookie `access_token`. The gateway validates using configured issuer/JWKS; downstream permissions remain enforced by their services. Merely passing a cookie/query token to Gateway does not mean every downstream service accepts the same token transport.

## Keycloak and environment

| Variable | Default |
| --- | --- |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8080/realms/tech_map` |
| `KEYCLOAK_JWK_SET_URI` | `http://localhost:8080/realms/tech_map/protocol/openid-connect/certs` |

For StudyMap dev Compose, issuer remains the public `localhost` URL matching local token claims, while JWKS uses `http://keycloak:8080/realms/tech_map/protocol/openid-connect/certs`. Downstream targets use Docker service names and ports, such as `http://profile-service:8082`.

This application YAML does **not** import `.env` itself. Root Compose loads `api-gateway/.env` with `env_file`, then overrides explicit environment entries. For Maven/IDE runs, export the settings into the process or configure an environment loader. Do not assume editing `.env` automatically changes a host-run gateway.

## CORS

The allowed origin patterns are explicitly listed in Java: localhost ports 3000, 4000, 5173, 8082, 8090; 127.0.0.1 ports 5500 and 5173; the two configured Vercel origins; and `admin.memap.id.vn`, `roadmap.memap.id.vn`, `api.memap.id.vn` over HTTPS.

Methods: GET, POST, PUT, PATCH, DELETE, OPTIONS. Credentials are allowed; request headers are unrestricted. Exposed headers are `Authorization` and `Content-Disposition`, with a 3,600-second preflight cache. Change the Java configuration when adding a new browser origin.

## Run

From the **StudyMap root**, after preparing service environment files and infrastructure:

```powershell
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d --build api-gateway
docker compose -f docker-compose.yml -f docker-compose.dev.yml logs --tail 100 api-gateway
```

Root Compose starts the declared backend dependencies. Local Keycloak comes from the dev override; base Compose alone does not create it. See the [StudyMap setup guide](https://github.com/MinhPham204/studymap-platform#readme).

From this service directory, with Java 21 and process environment configured:

```powershell
./mvnw.cmd spring-boot:run
./mvnw.cmd test
./mvnw.cmd package -DskipTests
```

On Unix use `./mvnw`. The current test is `ApiGatewayApplicationTests`, a Spring context smoke test; there is no route/security integration suite here. Dockerfile builds skip tests. This repository has no standalone Compose file.

## Health and aggregated Swagger

- [Gateway health](http://localhost:8090/actuator/health)
- [Gateway Swagger UI](http://localhost:8090/swagger-ui.html)

| Service | OpenAPI path through Gateway |
| --- | --- |
| Profile | `/profile/api-docs` |
| Roadmap | `/roadmap/api-docs` |
| AI | `/ai/v3/api-docs` |
| Notification | `/notification/v3/api-docs` |
| Payment | `/payment/api-docs` |
| Storage | `/storage/api-docs` |

These are explicit entries in Swagger aggregation/security configuration, not a wildcard exemption for arbitrary service paths. The gateway's own Actuator exposure is `health,info,metrics`. Aggregation requires downstream services to be reachable and compatible; dependency declarations alone do not demonstrate successful runtime Swagger rendering.

## StudyMap automation

[notify-studymap.yml](.github/workflows/notify-studymap.yml) runs on `main` pushes or manually. With `STUDYMAP_DISPATCH_TOKEN`, it sends `api-gateway-main-updated` to StudyMap. Without the token it warns and skips; StudyMap's published updater also checks on a 15-minute schedule and supports manual runs.

The updater records the latest Gateway `main` commit on StudyMap's default branch. [Gateway main](https://github.com/MinhPham204/studymap-gateway/tree/main) opens the branch directly; a submodule entry opens its pinned commit.
# A3 public file routing

Gateway permits anonymous GETs only for UUID-shaped `/storage/file/{fileId}` info, `/access`, and `/download` paths. Storage still performs the authoritative per-request roadmap gRPC permission decision; gateway permissiveness only allows public Published file requests to reach that check. Upload, file lists, delete, and internal storage endpoints remain authenticated.
