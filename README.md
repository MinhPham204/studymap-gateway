# API Gateway — MeMap

Spring Cloud Gateway MVC — single entry point for all MeMap microservices.

**Port:** `8090`

## Routes

| Service | Path Prefix | Target | Port |
|---|---|---|---|
| profile-service | `/profile/**` | `PROFILE_SERVICE_URI` | 8082 |
| roadmap-service | `/roadmap/**` → rewrites to `/road-map/**` | `ROADMAP_SERVICE_URI` | 8083 |
| roadmap-ai-service | `/ai/**` | `AI_SERVICE_URI` | 8085 |
| notification-service | `/notification/**` | `NOTIFICATION_SERVICE_URI` | 8091 |
| payment-service | `/payment/**` | `PAYMENT_SERVICE_URI` | 8087 |
| storage-service | `/storage/**` | `STORAGE_SERVICE_URI` | 8088 |

## Tech Stack

| Technology | Version | Purpose |
|---|---|---|
| Java | 21 | Runtime |
| Spring Boot | 3.x | Framework |
| Spring Cloud Gateway MVC | 2025.x | Routing |
| Spring Security OAuth2 | 6.x | JWT validation |
| Keycloak | — | Identity Provider (JWKS source) |

## Security

JWT validation at gateway layer via Keycloak JWKS URI. All routes require valid bearer token except:

- `/profile/authentication/**` — login, token refresh
- `/profile/users/register`, `/profile/users/forgot-password`
- `/*/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` — API docs
- `/*/actuator/**` — health checks

## Aggregated Swagger UI

`http://localhost:8090/swagger-ui.html` — aggregates API docs from all downstream services.

## Running

```bash
cd api-gateway
./mvnw spring-boot:run
```

## Environment Variables

| Variable | Default | Description |
|---|---|---|
| `KEYCLOAK_ISSUER_URI` | required | Keycloak realm issuer URL |
| `PROFILE_SERVICE_URI` | `http://localhost:8082` | Profile service base URL |
| `ROADMAP_SERVICE_URI` | `http://localhost:8083` | Roadmap service base URL |
| `AI_SERVICE_URI` | `http://localhost:8085` | AI service base URL |
| `NOTIFICATION_SERVICE_URI` | `http://localhost:8091` | Notification service base URL |
| `PAYMENT_SERVICE_URI` | `http://localhost:8087` | Payment service base URL |
| `STORAGE_SERVICE_URI` | `http://localhost:8088` | Storage service base URL |

## CORS

Configured for:
- `http://localhost:5173` (memap-frontend dev)
- `http://localhost:4000` (memap-admin-frontend dev)
- `https://roadmap.memap.id.vn` (production)
