# RideAlert

[![CI](https://github.com/krnike96/ride-alert/actions/workflows/ci.yml/badge.svg)](https://github.com/krnike96/ride-alert/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

RideAlert is a multi-tenant driver fatigue detection and fleet safety platform. The Android client performs on-device eye-closure and vehicle-motion analysis with offline-first persistence, syncs trip and fatigue event metadata to a Spring Boot backend backed by PostgreSQL, and streams live updates to a React fleet operations dashboard over STOMP/WebSocket.

The original forked Node.js baseline is preserved in git at tag `v0-forked-baseline`. The legacy `ridealert-backend-node/` directory and stale forked APK have been retired.

---

## Live Deployment

| Component | URL / Host | Notes |
| :--- | :--- | :--- |
| **Web Dashboard** | https://ride-alert-dashboard.vercel.app | Deployed on Vercel (Hobby, free) |
| **Backend API** | https://ridealert-backend-hbsj.onrender.com | Deployed on Render (Singapore, Free Docker; ~30-60s cold start after 15 min idle) |
| **API Health** | https://ridealert-backend-hbsj.onrender.com/actuator/health | Liveness and readiness probes |
| **Database** | Neon PostgreSQL 16 | Permanent free tier with Flyway `V1` to `V4` migrations |
| **Android APK** | [Latest GitHub Release](https://github.com/krnike96/ride-alert/releases/latest) | Direct install, pre-configured for the live backend |

To deploy your own zero-cost instance without a credit card, follow [DEPLOYMENT.md](DEPLOYMENT.md).

---

## Repository Structure

```text
ride-alert/
├── .github/workflows/ci.yml   # GitHub Actions CI (backend, dashboard, Android)
├── compose.yaml               # Local PostgreSQL 16 Docker Compose service
├── render.yaml                # Render Blueprint for free Docker backend deployment
├── DEPLOYMENT.md              # Step-by-step free deployment guide (Neon + Render + Vercel)
├── LICENSE                    # MIT License
├── .env.example               # Environment variable template for local database
├── ridealert-backend/         # Java 21 / Spring Boot 3.5.16 REST + STOMP API + Dockerfile
├── ridealert-dashboard/       # React 19 / TypeScript / Vite 8 / Tailwind v4 fleet dashboard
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
|  Room v4 + WorkManager sync       |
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
|  Flyway V1-V4, Bucket4j           |
|  Scheduled Retention Cleanup      |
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
|  & audit logs  | |  OpenStreetMap, Recharts      |
+----------------+ +-------------------------------+
```

---

## Module Summaries

### Backend (`ridealert-backend/`)
- **Stack:** Java 21, Spring Boot `3.5.16`, Spring Security 6 (OAuth2 Resource Server JWT), PostgreSQL 16, Flyway (`V1` to `V4`), Spring WebSocket/STOMP, Bucket4j, SpringDoc OpenAPI (`dev` profile only), Testcontainers, ArchUnit.
- **Vehicles & Traceability (`V4`):**
  - Full vehicle CRUD (`GET` with `includeInactive`, `POST`, `PATCH`, `DELETE` soft-deactivate) strictly scoped by `company_id`.
  - One-driver-one-active-vehicle assignments (`PUT/DELETE /api/v1/vehicles/{id}/assignment`) enforced at the database level via partial unique indexes on `vehicles.assigned_driver_id` and `vehicle_assignments`, with paginated audit history (`GET /api/v1/vehicles/{id}/assignments`).
  - Automatic unassignment on vehicle deactivation or driver archival. `TripService` stamps the driver's active assigned vehicle when `vehicleId` is omitted, and `FleetAnalyticsService`, `AlertService`, and `DriverService` expose vehicle registration details without N+1 queries.
- **Scheduled Retention:** `SchedulingConfig` activates `RetentionService.runScheduledCleanup()` daily at `03:00 UTC` (configurable via `app.retention.cleanup-cron`) to prune expired/revoked refresh tokens (7-day grace window) and old fatigue events (`eventRetentionDays`).
- **Security Controls:**
  - Fail-closed startup (no default `dev` profile; requires explicit profile and strong Base64 `JWT_SECRET` >= 256 bits).
  - BCrypt (cost 12) password/PIN hashing, login timing mitigation, account lockout with post-expiry reset, and generic `"Invalid credentials."` responses.
  - Refresh token SHA-256 hashing, `PESSIMISTIC_WRITE` rotation locking, reuse detection revoking all subject sessions, explicit `app.cookie.secure` / `app.cookie.same-site`, `Origin` validation for cookie auth endpoints, and `Cache-Control: no-store` on token responses.
  - Strict channel separation: web `USER` refresh tokens require HttpOnly cookies; mobile `DRIVER` tokens use request/response body.
  - Rate limiting on `/api/v1/auth/**` using normalized endpoint categories and bounded eviction.
  - Strict CORS allowlist (no wildcards), tenant-scoped queries across REST and STOMP, rejection of client STOMP `SEND` frames, exact subscribe suffix allowlist (`events`, `trips`, `alerts`), and RFC 7807 `ProblemDetail` responses without leaking stack traces or PII.
- **Container:** Multi-stage Alpine `Dockerfile` (Temurin 21 JRE, non-root `ridealert` user, container-aware JVM flags tuned for 512MB free hosts).

### Web Dashboard (`ridealert-dashboard/`)
- **Stack:** React `19.2.8`, TypeScript `7.1.2`, Vite `8.4.6`, Tailwind CSS `v4`, Radix UI Dialog/Drawer, CVA, `sonner` toasts, React Router `7.18.3`, Axios, `@stomp/stompjs`, Leaflet + React-Leaflet (free OpenStreetMap tiles with light/dark CSS filters), Recharts, `lucide-react`, bundled Latin font subsets (`Manrope`, `Inter`, `IBM Plex Mono`).
- **Design System:** Cool Slate (`#F8FAFC` / `#FFFFFF` / `#E2E8F0` / `#0F172A`) and Royal Blue (`#2563EB`) palette with light default and dark mode support (`#090D16` / `#0F1623`), pinned viewport sidebar (`100dvh`), and route-level lazy loading with Rolldown chunk splitting.
- **Screens:** Sign In (`/login`), Register Fleet (`/signup`), Overview (`/`) with hourly stacked bar chart and incident map preview, Live Incidents Map (`/live`), Alert Queue (`/alerts`), Safety Events (`/events` with vehicle linkage and detail drawer), Analytics (`/analytics`, bounded 90-day client query with cap warnings and daily summary table), Drivers (`/drivers`, `/add-driver`, `/drivers/:driverId` showing assigned vehicle), Vehicles (`/vehicles` with full CRUD, `Active`/`All` filter, Assign/Reassign/Unassign controls, and assignment History drawer), and Settings (`/settings`).
- **Resilience & Security:** In-memory access token with HttpOnly refresh cookie, cross-tab refresh locking (`navigator.locks`), STOMP `beforeConnect` token sync, auth-generation guards, debounced realtime updates, sequence guards against stale responses, and CSP/security headers in `vercel.json`. Zero production dependency vulnerabilities (`npm audit --omit=dev`).

### Android Client (`ridealert-android/`)
- **Stack:** Kotlin `2.3.20`, AGP `9.0.1`, Jetpack Compose Material 3, Navigation 3, CameraX `1.4.0` inside `LifecycleService`, ML Kit Face Detection `16.1.6`, Room `2.8.5` (KSP `2.3.16`), WorkManager `2.10.0`, Retrofit `2.11.0`, OkHttp, EncryptedSharedPreferences (`AES256_SIV` / `AES256_GCM`).
- **Detection Engine (Pure Unit-Tested Domain Layer):**
  - `EyeClosureAnalyzer`: episode-based closure tracking (`WARNING` at prolonged closure, `CRITICAL` microsleep), treats `NoFaceDetected` separately from eyes open, requires sustained eyes-open to clear warning state.
  - `DriftAnalyzer`: accelerometer and gyroscope anomaly detection with `CRITICAL` preemption over active `WARNING` debounce windows.
  - `LightConditionClassifier` & `FatigueFusionEngine`: graduated dual-signal fusion with low-light fallback (including throttled ~1 Hz camera Y-plane frame luminance fallback when no hardware light sensor exists), monotonic `elapsedRealtime()` clock, thread-safe transitions, and explicit manual acknowledgment required for `CRITICAL` alarms.
- **Offline-First & Hardening:**
  - All monitoring executes inside `FatigueMonitoringService` with a custom monochrome shield-pulse notification icon (`ic_stat_ridealert.xml`).
  - Room v4 with non-destructive `MIGRATION_3_4` and exported schema tracked in `ridealert-android/app/schemas/`.
  - Caches assigned vehicle details via `GET /api/v1/drivers/me`, displays **Assigned vehicle** in `ProfileScreen`, and stamps `vehicleId` onto local trips so offline trips preserve the vehicle assigned when the trip started.
  - `FatigueSyncWorker.syncNow()` uses `ExistingWorkPolicy.REPLACE` with linear 30s backoff (preventing long retry lockups), paired with a manual **Sync now** button in `ActivityScreen`.
  - Dynamic OkHttp token interceptor, locked refresh double-check clearing session only on `401`/`403`, high-priority notification channel for `CRITICAL` alerts, bounded `WakeLock`, audio focus, DND-safe volume handling, and `ToneGenerator` fallback.
  - `cloud-backup` and `device-transfer` explicitly exclude preferences and database files.

---

## Core API Contract (`/api/v1`)

| Area | Endpoint | Method | Roles |
| :--- | :--- | :--- | :--- |
| Auth | `/api/v1/auth/admin/signup` | `POST` | Public |
| Auth | `/api/v1/auth/admin/login` | `POST` | Public |
| Auth | `/api/v1/auth/driver/login` | `POST` | Public |
| Auth | `/api/v1/auth/refresh` | `POST` | Cookie (`USER`) / Body (`DRIVER`) |
| Auth | `/api/v1/auth/logout` | `POST` | Public |
| Drivers | `/api/v1/drivers` | `POST` | `ADMIN` |
| Drivers | `/api/v1/drivers` | `GET` | `ADMIN`, `OPERATOR` |
| Drivers | `/api/v1/drivers/me` | `GET` | `DRIVER` |
| Drivers | `/api/v1/drivers/{id}` | `GET` | `ADMIN`, `OPERATOR` |
| Drivers | `/api/v1/drivers/{id}` | `DELETE` | `ADMIN` |
| Drivers | `/api/v1/drivers/{id}/reset-pin` | `POST` | `ADMIN` |
| Vehicles | `/api/v1/vehicles` | `GET` | `ADMIN`, `OPERATOR`, `DRIVER` |
| Vehicles | `/api/v1/vehicles` | `POST` | `ADMIN` |
| Vehicles | `/api/v1/vehicles/{id}` | `PATCH`, `DELETE` | `ADMIN` |
| Vehicles | `/api/v1/vehicles/{id}/assignment` | `PUT`, `DELETE` | `ADMIN` |
| Vehicles | `/api/v1/vehicles/{id}/assignments` | `GET` | `ADMIN`, `OPERATOR` |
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
- Node.js 20+ (tested on Node `22`/`24`)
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
To build an APK targeting your live backend without USB:
```bash
cd ridealert-android
./gradlew assembleDebug -PapiBaseUrl=https://ridealert-backend-hbsj.onrender.com/
```

---

## Verification Commands

```bash
# Backend (39 tests including Testcontainers PostgreSQL and ArchUnit)
cd ridealert-backend && ./mvnw -B test

# Web Dashboard (typecheck, oxlint, Vitest 12 tests, production Vite build)
cd ridealert-dashboard && npm run typecheck && npm run lint && npm test && npm run build

# Android App (pure domain unit tests + debug APK build, 0 Kotlin warnings)
cd ridealert-android && ./gradlew --no-daemon testDebugUnitTest assembleDebug
```

---

## Production Notes

- Before distributing publicly on the Google Play Store, replace the placeholder `applicationId` (`com.example.ridealert`) in `ridealert-android/app/build.gradle.kts` and sign an `assembleRelease` build using a private keystore kept strictly outside git.
- Full free deployment instructions (Neon + Render + Vercel) are documented in [DEPLOYMENT.md](DEPLOYMENT.md).

---

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) for details.
