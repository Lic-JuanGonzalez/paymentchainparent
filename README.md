# PaymentChain

A Spring Cloud microservices playground simulating a small payment/banking domain: customers, products, and transactions, fronted by an API Gateway with OAuth2/Keycloak authentication, backed by centralized configuration, service discovery, and centralized monitoring.

## Architecture

```
                         ┌─────────────────┐
                         │  API Gateway    │  :8080
                         │ (Spring Cloud   │
                         │  Gateway)       │
                         └────────┬────────┘
                                  │ lb:// (via Eureka)
        ┌─────────────────────────┼─────────────────────────┐
        ▼                         ▼                         ▼
 ┌─────────────┐          ┌─────────────┐          ┌──────────────────┐
 │  Customer   │◄────────►│  Product    │          │  Transactions    │
 │  Service    │  WebClient│  Service    │          │  Service         │
 └─────────────┘          └─────────────┘          └──────────────────┘
        │                         │                         │
        └────────────┬────────────┴─────────────┬───────────┘
                      ▼                          ▼
              ┌───────────────┐          ┌───────────────┐
              │ Eureka Server │  :8761   │ Config Server │  :8888
              └───────────────┘          └───────────────┘
                      ▲
                      │
              ┌───────────────┐          ┌───────────────┐
              │ Admin Server  │  :8762   │ Keycloak       │  :8091
              │ (Spring Boot  │          │ Adapter (BFF)  │  :8088
              │  Admin)       │          └───────┬────────┘
              └───────────────┘                  ▼
                                          ┌───────────────┐
                                          │ Keycloak      │  :8091
                                          │ Server        │
                                          └───────────────┘
```

Every service (except Eureka itself) registers with **Eureka** for service discovery and pulls shared configuration from the **Config Server**. Business services talk to each other over `lb://` load-balanced URIs instead of hardcoded hosts. The **API Gateway** is the single entry point for external clients and enforces authentication on protected routes by validating Bearer tokens against the **Keycloak Adapter**, which in turn talks to the **Keycloak Server** (OIDC provider).

## Modules

| Module | Port | Description |
|---|---|---|
| `infraestructuradomain/eurekaServer` | 8761 | Service registry (Netflix Eureka) |
| `infraestructuradomain/configserver` | 8888 | Centralized configuration (Spring Cloud Config, filesystem/native backend) |
| `infraestructuradomain/apigateway` | 8080 | Reactive API Gateway (Spring Cloud Gateway) — routing + auth enforcement |
| `infraestructuradomain/keycloackAdapter` | 8088 | BFF facade over Keycloak: login/logout/refresh/token-validation, exposes roles to the gateway |
| `infraestructuradomain/adminServer` | 8762 | Centralized monitoring dashboard (Spring Boot Admin) |
| `businessdomain/customer` | 8080* | Customer CRUD + aggregated view (`/customer/full`) combining customer, product, and transaction data |
| `businessdomain/product` | 8083 | Product catalog CRUD |
| `businessdomain/transactions` | 8082 | Transaction ledger: balance/commission calculation, status & channel tracking |

\* `customer` has no host-published port by default — it's reached through the gateway or via Eureka service discovery internally. `product` and `transactions` are exposed directly for local debugging.

External infra (via `docker-compose.yml`): PostgreSQL (`postgres:16-alpine`), pgAdmin4, and a standalone Keycloak server (`keycloak/keycloak:26.7.0`, Quarkus-based).

## Tech stack

- **Java 17**
- **Spring Boot 3.2.2** / **Spring Cloud 2023.0.0**
- Spring Cloud Netflix **Eureka** (discovery)
- Spring Cloud **Config Server** (native/filesystem profile)
- Spring Cloud **Gateway** (WebFlux-based routing + custom filters)
- Spring Cloud **LoadBalancer** (`@LoadBalanced` WebClient / `lb://`)
- Spring **Security 6** — `SecurityFilterChain` bean style (no deprecated `WebSecurityConfigurerAdapter`)
- Spring Security **OAuth2 Resource Server** (`NimbusJwtDecoder` against Keycloak's JWKS endpoint)
- **Keycloak 26.7.0** (Quarkus distribution) as OIDC provider
- **Spring Boot Admin 3.2.3** (codecentric) for centralized service monitoring
- **Spring Data JPA** + **H2** (in-memory, dev/test) / **PostgreSQL 42.7.2 driver** (available for persistent storage)
- **Maven** multi-module reactor build
- **Docker** / **Docker Compose** for full-stack local orchestration

## Running locally

### Option A — Docker Compose (full stack)

```bash
mvn clean package -DskipTests   # builds all module jars, required before the Docker build step
docker compose up --build
```

This brings up all 8 Spring Boot services plus PostgreSQL, pgAdmin4, and Keycloak Server in one Docker network. Services resolve each other by Docker Compose service name (e.g. `configuration`, `registry-discovery`) rather than `localhost`.

To tear down (and wipe the Postgres volume):
```bash
docker compose down -v
```

### Option B — Run a single module locally (bare metal)

```bash
mvn install -pl <module-path> -am -DskipTests
cd <module-path>
mvn spring-boot:run
```
Each service defaults to `localhost` for Eureka/Config Server, so this works standalone as long as the Eureka Server and Config Server are already running (or the service tolerates their absence via `optional:` config import).

## Key endpoints

- Eureka dashboard: `http://localhost:8761`
- Spring Boot Admin dashboard: `http://localhost:8762`
- Config Server (Basic Auth `admin:qwerty`): `http://localhost:8888/{application}/{profile}`
- Keycloak admin console: `http://localhost:8091` (admin/admin in the Docker Compose setup)
- API Gateway: `http://localhost:8080` — routes to `/customer/**` and `/transaction/**`; `/customer/full/**` requires a Bearer token with the `Partners` role

## Notes

- Config Server security credentials (`admin:qwerty`) are propagated to every client via `spring.config.import`, parameterized through the `CONFIG_SERVER` environment variable (mirrors the existing `EUREKA_SERVER` pattern) so the same jar works both standalone and inside Docker Compose.
- The Keycloak realm (`PaymentChain`) is **not** pre-provisioned — it must be created manually through the Keycloak admin console before login/roles flows will work end-to-end.
