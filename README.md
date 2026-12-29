# RideAlert

RideAlert is a multi-tenant driver fatigue detection and fleet safety platform. The Android client performs on-device eye-closure and vehicle-motion analysis with offline-first persistence, syncs trip and fatigue event metadata to a Spring Boot backend backed by PostgreSQL, and streams live updates to a React fleet operations dashboard over STOMP/WebSocket.

The original forked Node.js baseline is preserved in git at tag `v0-forked-baseline`. The legacy `ridealert-backend-node/` directory and stale forked APK have been retired.

---

## Repository Structure

```text
ride-alert/
├── compose.yaml               # Local PostgreSQL 16 Docker Compose service
├── .env.example               # Environment variable template for local database
├── ridealert-backend/         # Java 21 / Spring Boot 3.5.16 REST + STOMP API
├── ridealert-dashboard/       # React 19 / TypeScript / Vite 8 fleet dashboard
├── ridealert-android/         # Kotlin / Jetpack Compose / CameraX / ML Kit client
└── README.md
```

---

## Architecture Overview

```text
+-----------------------------------+
|      Android Edge Client          |
|  CameraX + ML Kit (on-device)     |
|  Accelerometer / Gyro / Light     |
|  Room v3 + WorkManager sync       |
|  EncryptedSharedPreferences       |
+-----------------+-----------------+
                  |
        HTTPS / REST (/api/v1)
        JWT + Refresh Rotation
                  |
                  v
+-----------------------------------+
|    Spring Boot 3.5.16 Backend     |
|  Java 21, Spring Security 6       |
|  Flyway V1-V3, Bucket4j           |
|  Tenant-scoped JPA repositories   |
|  STOMP WebSocket Broker (/ws)     |
+--------+-----------------+--------+
         |                 |
   PostgreSQL 16     STOMP /topic/
   (UTC TIMESTAMPTZ)  companies/{id}/*
         |                 |
         v                 v
+----------------+ +-------------------------------+
|  PostgreSQL    | |  React 19 Web Dashboard       |
|  Multi-tenant  | |  In-memory JWT + HttpOnly     |
|  isolated data | |  refresh cookie, live alerts, |
|  & audit logs  | |  Leaflet map, Recharts views  |
+----------------+ +-------------------------------+
```

---

## Module Summaries

### Backend (`ridealert-backend/`)
- **Stack:** Java 21, Spring Boot `3.5.16`, Spring Security 6 (OAuth2 Resource Server JWT), PostgreSQL 16, Flyway (`V1` to `V3`), Spring WebSocket/STOMP, Bucket4j, SpringDoc OpenAPI (`dev` profile only), Testcontainers, ArchUnit.
- **Security Controls:**
  - Fail-closed startup (no default `dev` profile; requires explicit profile and strong Base64 `JWT_SECRET` >= 256 bits).
  - BCrypt (cost 12) password/PIN hashing, login timing mitigation, account lockout with post-expiry reset, and generic `"Invalid credentials."` responses.
  - Refresh token SHA-256 hashing, `PESSIMISTIC_WRITE` rotation locking, reuse detection revoking all subject sessions, explicit `app.cookie.secure` / `app.cookie.same-site`, `Origin` validation for cookie auth endpoints, and `Cache-Control: no-store` on token responses.
  - Strict channel separation: web `USER` refresh tokens require HttpOnly cookies; mobile `DRIVER` tokens use request/response body.
  - Rate limiting on `/api/v1/auth/**` using normalized endpoint categories and bounded idle/oldest eviction.
  - Strict CORS allowlist (no wildcards), tenant-scoped queries across REST and STOMP, rejection of client STOMP `SEND` frames, exact subscribe suffix allowlist (`events`, `trips`, `alerts`), RFC 7807 ProblemDetail error responses (`400`/`401`/`403`/`404`/`405`/`409`/`429`/`500`) without leaking stack traces or PII.

### Web Dashboard (`ridealert-dashboard/`)
- **Stack:** React `19.2.8`, TypeScript `7.1.2`, Vite `8.2.2`, React Router `7.18.3`, Axios, `@stomp/stompjs`, Leaflet + React-Leaflet, Recharts, `lucide-react`, bundled Latin font subsets (`Manrope`, `Inter`, `IBM Plex Mono`).
- **Design System:** Industrial safety palette (`#17252D` Deep Slate, `#F3F5F2` Mist, `#F2A900` Signal Amber, `#D94841` Alert Red), light mode default with dark mode support, CSS custom properties, pinned viewport sidebar, and route-level lazy loading with Rolldown chunk splitting.
- **Screens:** Sign In (`/login`), Register Fleet (`/signup`), Overview (`/`) with hourly stacked bar chart and incident map preview, Live Incidents Map (`/live`), Alert Queue (`/alerts`), Safety Events (`/events` with detail drawer), Analytics (`/analytics`, bounded 90-day client query with cap warnings and daily summary table), Drivers (`/drivers`, `/add-driver`, `/drivers/:driverId` with Overview/Trips/Safety Events tabs), Vehicles (`/vehicles`), and Settings (`/settings` with theme toggle, read-only session details, and admin-only data retention cleanup).
- **Resilience:** In-memory access token with HttpOnly refresh cookie, cross-tab refresh locking (`navigator.locks`), silent refresh syncing into `AuthContext` and STOMP `beforeConnect`, auth-generation guards, debounced realtime updates, abort/sequence guards against stale responses, `Escape`/scroll-lock/focus-restore dialogs, and CSP/security headers in `vercel.json`.

### Android Client (`ridealert-android/`)
- **Stack:** Kotlin `2.3.20`, AGP `9.0.1`, Jetpack Compose Material 3, Navigation 3, CameraX `1.4.0` inside `LifecycleService`, ML Kit Face Detection `16.1.6`, Room `2.8.5` (KSP `2.3.16`), WorkManager `2.10.0`, Retrofit `2.11.0`, OkHttp, EncryptedSharedPreferences (`AES256_SIV` / `AES256_GCM`).
- **Detection Engine (Pure Unit-Tested Domain Layer):**
  - `EyeClosureAnalyzer`: episode-based closure tracking (`WARNING` at prolonged closure, `CRITICAL` microsleep), treats `NoFaceDetected` separately from eyes open, requires sustained eyes-open to clear warning state.
  - `DriftAnalyzer`: accelerometer and gyroscope anomaly detection with `CRITICAL` preemption over active `WARNING` debounce windows.
  - `LightConditionClassifier` & `FatigueFusionEngine`: graduated dual-signal fusion with low-light motion fallback, monotonic `elapsedRealtime()` clock, thread-safe transitions, and explicit manual acknowledgment required for `CRITICAL` alarms.
- **Offline-First & Hardening:**
  - All monitoring (CameraX `ImageAnalysis`, ML Kit, sensors, GPS, alarms, Room writes) executes inside `FatigueMonitoringService` so detection continues across tab switches and backgrounding.
  - Escalated `CRITICAL` fusion state persists and syncs as `CRITICAL`.
  - Room queries and WorkManager sync are strictly scoped by `driverId` to prevent cross-driver leakage on shared devices.
  - Atomic `markCreatedAtomic` preserves `PENDING_END` if a trip ends mid-flight; `endTrip` waits until all events for that trip have synced; non-destructive Room setup preserves unsynced records.
  - Dynamic OkHttp token interceptor, locked refresh double-check clearing session only on `401`/`403`, automatic redirect to Login on session expiry, high-priority notification channel for `CRITICAL` alerts, bounded `WakeLock`, audio focus, DND-safe volume handling, and `ToneGenerator` fallback.
  - Cleartext traffic disabled in release builds (debug localhost override only); `cloud-backup` and `device-transfer` explicitly exclude preferences and database files.

---

## Core API Contract (`/api/v1`)

| Area | Endpoint | Method | Roles |
| :--- | :--- | :--- | :--- |
| Auth | `/api/v1/auth/admin/signup` | `POST` | Public |
| Auth | `/api/v1/auth/admin/login` | `POST` | Public |
| Auth | `/api/v1/auth/driver/login` | `POST` | Public |
| Auth | `/api/v1/auth/refresh` | `POST` | Cookie (`USER`) / Body (`DRIVER`) |
| Auth | `/api/v1/auth/logout` | `POST` | Public |
| Drivers | `/api/v1/drivers` | `GET`, `POST` | `ADMIN`, `OPERATOR` |
| Drivers | `/api/v1/drivers/me` | `GET` | `DRIVER` |
| Drivers | `/api/v1/drivers/{id}` | `DELETE` | `ADMIN`, `OPERATOR` |
| Drivers | `/api/v1/drivers/{id}/reset-pin` | `POST` | `ADMIN`, `OPERATOR` |
| Vehicles | `/api/v1/vehicles` | `GET`, `POST` | `ADMIN`, `OPERATOR`, `DRIVER` |
| Trips | `/api/v1/trips` | `GET`, `POST` | `ADMIN`, `OPERATOR`, `DRIVER` |
| Trips | `/api/v1/trips/{tripId}/end` | `PATCH` | `DRIVER` |
| Fatigue | `/api/v1/trips/{tripId}/fatigue-events` | `POST` | `DRIVER` |
| Fatigue | `/api/v1/trips/{tripId}/fatigue-events/batch` | `POST` | `DRIVER` |
| Alerts | `/api/v1/alerts` | `GET` | `ADMIN`, `OPERATOR` |
| Alerts | `/api/v1/alerts/{id}/acknowledge` | `PATCH` | `ADMIN`, `OPERATOR` |
| Fleet | `/api/v1/fleet/summary` | `GET` | `ADMIN`, `OPERATOR` |
| Fleet | `/api/v1/fleet/incidents` | `GET` | `ADMIN`, `OPERATOR` |
| Fleet | `/api/v1/fleet/drivers/{driverId}/overview` | `GET` | `ADMIN`, `OPERATOR` |
| Fleet | `/api/v1/fleet/drivers/{driverId}/fatigue-trend` | `GET` | `ADMIN`, `OPERATOR` |
| Fleet | `/api/v1/fleet/retention/run` | `POST` | `ADMIN` |

**STOMP WebSocket Endpoint:** `/ws` (authenticated on `CONNECT` with `Authorization: Bearer <token>` for `ADMIN` and `OPERATOR` roles; client `SEND` frames denied).
**Server Broadcast Topics:** `/topic/companies/{companyId}/events`, `/topic/companies/{companyId}/trips`, `/topic/companies/{companyId}/alerts`.

---

## Local Development

### Prerequisites
- Java 21 (Temurin JDK 21 recommended)
- Docker & Docker Compose
- Node.js 20+ (tested on Node `24.15.0`)
- Android SDK 36 (for building/running `ridealert-android/`)

### 1. Start PostgreSQL
```bash
docker compose up -d
```

### 2. Start Backend (`ridealert-backend/`)
```bash
cd ridealert-backend
export JWT_SECRET="$(openssl rand -base64 48)"
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```
Health check: `http://127.0.0.1:8080/actuator/health`  
Swagger UI (`dev` profile only): `http://127.0.0.1:8080/swagger-ui.html`

### 3. Start Web Dashboard (`ridealert-dashboard/`)
```bash
cd ridealert-dashboard
npm install
npm run dev -- --host 127.0.0.1 --port 5173
```
Dashboard URL: `http://127.0.0.1:5173/`

### 4. Build and Run Android App (`ridealert-android/`)
For an Android emulator, default `API_BASE_URL` targets `http://10.0.2.2:8080/`.  
For a physical USB device with `adb reverse`:
```bash
adb reverse tcp:8080 tcp:8080
cd ridealert-android
./gradlew assembleDebug -PapiBaseUrl=http://127.0.0.1:8080/
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Verification Commands

```bash
# Backend (38 tests including Testcontainers PostgreSQL and ArchUnit)
cd ridealert-backend && ./mvnw -B test

# Web Dashboard (typecheck, oxlint, Vitest 12 tests, production Vite build)
cd ridealert-dashboard && npm run typecheck && npm run lint && npm test && npm run build

# Android App (pure domain unit tests + debug APK build)
cd ridealert-android && ./gradlew --no-daemon testDebugUnitTest assembleDebug
```

---

## Remaining Deployment Items (Phase 7)

- Add `ridealert-backend/Dockerfile`, `.dockerignore`, and `application-prod.yml` (with reverse proxy `server.forward-headers-strategy` and health probes).
- Add `.github/workflows/` CI pipeline covering backend, web, and Android checks.
- Replace placeholder Android release `API_BASE_URL` (`https://api.ridealert.example/`) and `applicationId` (`com.example.ridealert`) with production values before signing a release APK.
- Configure production cross-site cookie strategy (same-site domain proxy or `COOKIE_SAME_SITE=None` with `COOKIE_SECURE=true`).
