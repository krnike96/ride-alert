# RideAlert Free Deployment Guide (Zero Cost, No Credit Card)

This stack deploys RideAlert completely free without entering a credit card anywhere:

- **Database:** [Neon](https://neon.tech) (permanent free PostgreSQL 16, no card required)
- **Backend:** [Render](https://render.com) Free Web Service (Docker, no card required)
- **Web Dashboard:** [Vercel](https://vercel.com) Hobby (free, no card required)
- **Android APK:** Direct install from a build or GitHub Releases (no Google Play fee)

---

## Step 1: Create the Database on Neon (2 minutes)

1. Go to https://neon.tech and sign in with GitHub.
2. Click **Create Project**:
   - Name: `ridealert`
   - Postgres version: `16`
   - Region: pick the one closest to you (for example Singapore or Mumbai if available, and pick the matching region on Render in Step 2)
3. Once created, click **Connect** on the dashboard and copy the connection string. It looks like:
   ```text
   postgresql://neondb_owner:YOUR_PASSWORD@ep-something-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require
   ```
4. Split that single URL into three values for the backend:
   - `DATABASE_URL` = `jdbc:postgresql://ep-something.ap-southeast-1.aws.neon.tech/neondb?sslmode=require`
     *(Important: use `jdbc:postgresql://`, remove the `username:password@` part, and uncheck "Connection pooling" in Neon so you get the direct host without `-pooler`, which works cleanly with Flyway migrations.)*
   - `DATABASE_USERNAME` = `neondb_owner`
   - `DATABASE_PASSWORD` = `YOUR_PASSWORD`

You do NOT need to run any SQL manually. Flyway automatically creates all tables (`V1` through `V4`) the first time the backend starts.

---

## Step 2: Generate a Production JWT Secret

Run this once in your laptop terminal and keep the output handy for Step 3:

```bash
openssl rand -base64 48
```

This generates a valid Base64 key (at least 256 bits), which RideAlert requires before starting.

---

## Step 3: Deploy the Backend on Render (5 minutes)

1. Go to https://render.com and sign in with GitHub (do NOT enter a credit card).
2. Click **New +** -> **Blueprint** (or **Web Service** if you prefer filling in manually):
   - Select your GitHub repository: `krnike96/ride-alert`
   - Render will detect `render.yaml` automatically and configure the free Docker service with `rootDir: ridealert-backend`.
3. When prompted for environment variables, fill in:
   - `DATABASE_URL` = the `jdbc:postgresql://...` URL from Step 1
   - `DATABASE_USERNAME` = from Step 1
   - `DATABASE_PASSWORD` = from Step 1
   - `JWT_SECRET` = the Base64 string from Step 2
   - `CORS_ALLOWED_ORIGINS` = `http://localhost:5173` (temporary placeholder; you will replace this with your real Vercel URL in Step 5)
4. Click **Apply** / **Deploy** and wait for the Docker build to finish (first build takes ~4 to 7 minutes).
5. Copy your backend URL from the top of the Render service page, for example:
   ```text
   https://ridealert-backend.onrender.com
   ```
6. Open `https://ridealert-backend.onrender.com/actuator/health` in your browser. It should show:
   ```json
   {"status":"UP"}
   ```

*(If creating manually as a Web Service instead of a Blueprint: set Environment to **Docker**, Root Directory to `ridealert-backend`, Plan to **Free**, Health Check Path to `/actuator/health`, and add `SPRING_PROFILES_ACTIVE=prod`, `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=None` along with the 5 variables above.)*

---

## Step 4: Deploy the Web Dashboard on Vercel (2 minutes)

1. Go to https://vercel.com and click **Add New -> Project**.
2. Import your `krnike96/ride-alert` repository.
3. Configure:
   - **Root Directory:** `ridealert-dashboard` (important!)
   - **Framework Preset:** `Vite` (auto-detected)
   - **Build Command:** `npm run build`
   - **Output Directory:** `dist`
4. Add **Environment Variables**:
   - `VITE_API_URL` = `https://ridealert-backend.onrender.com/api/v1` (replace with your real Render URL)
   - `VITE_WS_URL` = `wss://ridealert-backend.onrender.com/ws` (note `wss://`, NOT `https://`)
5. Click **Deploy**.
6. Copy your live Vercel URL, for example:
   ```text
   https://ride-alert-xyz.vercel.app
   ```

---

## Step 5: Link Vercel Back to Render CORS

1. Open your `ridealert-backend` service in Render -> **Environment**.
2. Update `CORS_ALLOWED_ORIGINS` to your exact Vercel URL (NO trailing slash!):
   ```text
   https://ride-alert-xyz.vercel.app
   ```
3. Save changes and wait ~1 minute for Render to restart automatically.
4. Open your Vercel URL, sign up your admin account, register a driver and vehicle, and confirm everything loads cleanly.

---

## Step 6: Build the Android APK Pointing at Your Live Backend

Once your Render backend URL is live, build an installable APK on your laptop:

```bash
export JAVA_HOME="/usr/lib/jvm/temurin-21-jdk-amd64"
export ANDROID_HOME="$HOME/Android/Sdk"
cd /home/niket/Projects/ride-alert/ridealert-android
./gradlew assembleDebug -PapiBaseUrl=https://ridealert-backend.onrender.com/ --no-daemon
```

The APK will be at:
```text
ridealert-android/app/build/outputs/apk/debug/app-debug.apk
```

You can copy it straight to your phone or upload it to a GitHub Release on your repo. Notice you will no longer need USB cables or `adb reverse`.

*(Before publishing to a wider audience later, replace the placeholder `applicationId` in `ridealert-android/app/build.gradle.kts` and sign an `assembleRelease` build with a private keystore kept strictly outside git.)*

---

## Free-Tier Limitations to Know

- **Cold start on Render:** Free services sleep after 15 minutes of no traffic. The first request after sleep takes about 30 to 60 seconds to wake up. Once awake, it runs normally.
- **Neon compute pause:** Free Neon databases also pause when idle and wake automatically on the next connection (takes a second or two).
- **Cross-origin refresh cookies:** Because Vercel (`*.vercel.app`) and Render (`*.onrender.com`) are different domains, refresh cookies use `SameSite=None; Secure`. Standard Chrome, Edge, and Firefox handle this cleanly; strict third-party cookie blockers (like default Safari private mode or aggressive Brave shields) may require signing in again after a page refresh.
- **No surprise bills:** Neither Render free web services nor Neon free tier require a credit card, so you cannot be charged unexpectedly.
